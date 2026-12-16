package org.mailster.core.pop3;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import org.apache.mina.core.buffer.IoBuffer;
import org.apache.mina.core.filterchain.DefaultIoFilterChainBuilder;
import org.apache.mina.filter.codec.ProtocolCodecFilter;
import org.apache.mina.filter.codec.textline.LineDelimiter;
import org.apache.mina.filter.codec.textline.TextLineCodecFactory;
import org.apache.mina.filter.executor.ExecutorFilter;
import org.apache.mina.filter.executor.OrderedThreadPoolExecutor;
import org.apache.mina.filter.logging.LoggingFilter;
import org.apache.mina.transport.socket.SocketAcceptor;
import org.apache.mina.transport.socket.SocketSessionConfig;
import org.apache.mina.transport.socket.nio.NioSocketAcceptor;
import org.mailster.core.mail.SmtpMessage;
import org.mailster.core.pop3.mailbox.MailBox;
import org.mailster.core.pop3.mailbox.Pop3User;
import org.mailster.core.pop3.mailbox.StoredSmtpMessage;
import org.mailster.core.pop3.mailbox.UserManager;
import org.mailster.core.smtp.MailsterConstants;
import org.mailster.gui.prefs.ConfigurationManager;
import org.mailster.util.StringUtilities;
import org.mailster.util.ThreadFactoryUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ---<br>
 * Mailster (C) 2007-2009 De Oliveira Edouard
 * <p>
 * This program is free software; you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by the Free Software
 * Foundation; either version 2 of the License, or (at your option) any later
 * version.
 * <p>
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU General Public License for more
 * details.
 * <p>
 * You should have received a copy of the GNU General Public License along with
 * this program; if not, write to the Free Software Foundation, Inc., 675 Mass
 * Ave, Cambridge, MA 02139, USA.
 * <p>
 * See&nbsp; <a href="http://tedorg.free.fr/en/projects.php" target="_parent">Mailster
 * Web Site</a> <br>
 * ---
 * <p>
 * MailsterPop3Service.java - The POP3 service controller.
 * 
 * @author <a href="mailto:doe_wanted@yahoo.fr">Edouard De Oliveira</a>
 * @version $Revision: 1.3 $, $Date: 2009/04/05 12:01:47 $
 */
public class MailsterPop3Service
{
    /**
     * This is the official POP3 port number.
     */
    public static final int POP3_PORT = 110;

    /** Maximum time to wait for the asynchronous MINA bind to complete. */
    private static final long BIND_TIMEOUT_MS = 5000L;

    /** Maximum time to wait for the worker executor to terminate. */
    private static final long SHUTDOWN_TIMEOUT_MS = 5000L;

    private static final Logger LOG = 
    	LoggerFactory.getLogger(MailsterPop3Service.class);
    
    private SocketAcceptor acceptor;
    private ExecutorService executor;
    private InetSocketAddress iSocketAddr;
    private SocketSessionConfig config;
    private Pop3ProtocolHandler handler;
    
    private UserManager userManager = new UserManager();    

    private String host;
    private int port = POP3_PORT;
    
    private boolean debugEnabled;
    
    public MailsterPop3Service() throws Exception
    {        
        initService();
    }
    
    private void initService() throws Exception
    {
        IoBuffer.setUseDirectBuffer(false);

        acceptor = new NioSocketAcceptor(
        		Runtime.getRuntime().availableProcessors() + 1);
        config = acceptor.getSessionConfig();
        config.setReuseAddress(true);
        DefaultIoFilterChainBuilder chain = acceptor.getFilterChain();

        chain.addLast("codec", new ProtocolCodecFilter(
        		new TextLineCodecFactory(
                		MailsterConstants.DEFAULT_CHARSET, 
                		LineDelimiter.CRLF, 
                		LineDelimiter.CRLF)));

		// MINA's ExecutorFilter does NOT preserve per-session event order when
		// given a plain Executor: events for the same session can be dispatched
		// to different threads and run out of order, which corrupts the POP3
		// auth state machine (e.g. a DIGEST-MD5 rspauth read). OrderedThreadPoolExecutor
		// serializes events per session, which is what MINA's own convenience
		// constructors use internally.
		executor = new OrderedThreadPoolExecutor(
				0, 16, 30L, TimeUnit.SECONDS,
				ThreadFactoryUtilities.createFactory("POP3 Thread", true));
		chain.addLast("threadPool", new ExecutorFilter(executor));
		
        handler = new Pop3ProtocolHandler(userManager);
    }
    
    public void startService(boolean debug) throws IOException
    {
    	this.debugEnabled = debug;
        if (debugEnabled)
        	acceptor.getFilterChain().
        		addBefore("codec", "logger", new LoggingFilter());

        if (host == null)
            iSocketAddr = new InetSocketAddress(port);
        else
            iSocketAddr = new InetSocketAddress(InetAddress.getByName(host), port);
        
		acceptor.setHandler(handler);
        acceptor.bind(iSocketAddr);
        waitForBind();
    }

    /**
     * MINA's {@code bind()} is asynchronous: it returns before the server
     * socket is actually accepting connections. Callers (typically a client
     * connecting right after {@code startService()}) would otherwise race the
     * bind and get a {@code ConnectException}. This polls until the acceptor
     * is active, or fails fast with a clear {@link IOException} if the bind
     * does not complete in time (e.g. port already in use).
     */
    private void waitForBind() throws IOException
    {
        long deadline = System.currentTimeMillis() + BIND_TIMEOUT_MS;
        while (!acceptor.isActive())
        {
            if (System.currentTimeMillis() > deadline)
                throw new IOException("POP3 service could not bind to "
                        + iSocketAddr + " within " + BIND_TIMEOUT_MS + " ms");
            try
            {
                Thread.sleep(10L);
            }
            catch (InterruptedException e)
            {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while waiting for POP3 bind", e);
            }
        }
    }
    
    public String getOutputDirectory()
    {
        return ConfigurationManager.CONFIG_STORE.
            getString(ConfigurationManager.DEFAULT_ENCLOSURES_DIRECTORY_KEY);
    }
    
    public void setUsingAPOPAuthMethod(boolean usingAPOPAuthMethod)
    {
        handler.setUsingAPOPAuthMethod(usingAPOPAuthMethod);
    }

    public void setSecureAuthRequired(boolean secureAuthRequired)
    {
        handler.setSecureAuthRequired(secureAuthRequired);
    }
    
    public void stopService() throws IOException
    {
    	if (debugEnabled)
    		acceptor.getFilterChain().remove("logger");
    	
    	try { 
			acceptor.unbind(); 
		} catch (Exception e) { e.printStackTrace(); }
		
		try { 
			executor.shutdown(); 
			if (!executor.awaitTermination(SHUTDOWN_TIMEOUT_MS, TimeUnit.MILLISECONDS))
			{
				executor.shutdownNow();
				executor.awaitTermination(SHUTDOWN_TIMEOUT_MS, TimeUnit.MILLISECONDS);
			}
		} catch (Exception e) { e.printStackTrace(); }
    }

    public void shutdownService() throws IOException
    {
        try
        {
            stopService();
        }
        catch (IOException e)
        {
        	throw e;
        }
        finally
        {
            executor.shutdown();
        }
    }

    public void removeAllMessages()
    {
    	userManager.getMailBoxManager().removeAllMessages();
    }    
    
    public void removeMessage(StoredSmtpMessage msg)
    {
    	userManager.getMailBoxManager().removeMessage(msg);
    }
    
    public StoredSmtpMessage storeMessage(SmtpMessage msg)
    {
        for (String recipient : msg.getRecipients())
        {
            int pos = recipient.indexOf('<');
        	if ( pos > -1)
        		recipient = recipient.substring(pos + 1, recipient.indexOf('>'));
        	
            LOG.debug("Storing new message in mailbox of recipient <{}>", recipient);
            Pop3User user = userManager.getUserByEmail(recipient);
            MailBox mbox = userManager.getMailBoxManager().getMailBoxByUser(user);
            if (mbox != null)
            	mbox.storeMessage(msg);
        }
        
        return userManager.getMailBoxManager().addMessageToSpecialAccount(msg);
    }

    public UserManager getUserManager()
    {
        return userManager;
    }

    public void setPort(int port)
    {
        this.port = port;
    }

    public int getPort()
    {
        return port;
    }

    /**
     * Returns the port on which the server is listening ONLY if acceptor
     * is currently bound otherwise it returns null.
     * 
     * @return the listening port
     */
    public Integer getListeningPort()
    {
        return acceptor.isActive() ? 
        		new Integer(iSocketAddr.getPort()) : null;
    }

    public String getHost()
    {
        return host;
    }

    public void setHost(String host)
    {
        this.host = StringUtilities.isEmpty(host) ? null : host;
    }
}