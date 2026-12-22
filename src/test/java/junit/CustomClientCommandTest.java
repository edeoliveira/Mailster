package junit;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.opentest4j.AssertionFailedError;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;

import static org.junit.jupiter.api.Assertions.*;

import org.mailster.core.mail.SmtpMessage;
import org.mailster.core.smtp.MailsterSMTPServer;
import org.mailster.core.smtp.events.SMTPServerAdapter;
import org.mailster.core.smtp.events.SMTPServerEvent;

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
 * CustomClientCommandTest.java - Minimal client that tests smtp responses.
 * 
 * @author <a href="mailto:doe_wanted@yahoo.fr">Edouard De Oliveira</a>
 * @version $Revision: 1.3 $, $Date: 2009/01/31 13:40:37 $
 */
public class CustomClientCommandTest 
{
    private static final String FROM_ADDRESS = "from-addr@localhost";
    private static final String HOST_NAME = "localhost";
    private static final String TO_ADDRESS = "to-addr@localhost";
    private static final int SMTP_PORT = 1001;

    private BufferedReader input;
    private PrintWriter output;
    private MailsterSMTPServer server;
    private Socket socket;
    private List<SmtpMessage> messages = new ArrayList<>();

    @BeforeEach
    protected void setUp() 
    	throws Exception 
    {
        server = new MailsterSMTPServer(SMTP_PORT);
        server.start();
        socket = new Socket(HOST_NAME, SMTP_PORT);
        input = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        output = new PrintWriter(socket.getOutputStream(), true);
        server.addSMTPServerListener(new SMTPServerAdapter() {		
			public void started(SMTPServerEvent event) {
				messages.clear();
			}
			public void emailReceived(SMTPServerEvent event) {
				messages.add(event.getMessage());
			}
		});
    }

    @AfterEach
    protected void tearDown() 
    	throws Exception 
    {
        socket.close();
        server.stop();
    }

    @Test
    public void testBouncedMail() 
    	throws IOException, InterruptedException 
    {
        assertConnect(input);
        sendExtendedHello(HOST_NAME, output, input);
        sendMailFrom("", output, input);
        sendReceiptTo(TO_ADDRESS, output, input);
        sendDataStart(output, input);
        output.println("");
        output.println("Body");
        sendDataEnd(output, input);
        sendQuit(output, input);

        Thread.sleep(500);
        assertEquals(1, messages.size());
        Iterator<SmtpMessage> emailIter = messages.iterator();
        SmtpMessage email = (SmtpMessage) emailIter.next();
        assertEquals("Body", email.getBody());
    }
    
    @Test
    public void testMailFromAfterReset() 
    	throws IOException, InterruptedException 
    {
        assertConnect(input);
        sendExtendedHello(HOST_NAME, output, input);
        sendMailFrom(FROM_ADDRESS, output, input);
        sendReceiptTo(TO_ADDRESS, output, input);
        sendReset(output, input);
        sendMailFrom(FROM_ADDRESS, output, input);
        sendReceiptTo(TO_ADDRESS, output, input);
        sendDataStart(output, input);
        output.println("");
        output.println("Body");
        sendDataEnd(output, input);
        sendQuit(output, input);

        Thread.sleep(500);        
        assertEquals(1, messages.size());
        Iterator<SmtpMessage> emailIter = messages.iterator();
        SmtpMessage email = (SmtpMessage) emailIter.next();
        assertEquals("Body", email.getBody());
    }

    @Test
    public void testMailFromWithInitialResetAfterHello() 
    	throws IOException, InterruptedException 
    {
        assertConnect(input);
        sendExtendedHello(HOST_NAME, output, input);
        sendReset(output, input);
        sendMailFrom(FROM_ADDRESS, output, input);
        sendReceiptTo(TO_ADDRESS, output, input);
        sendDataStart(output, input);
        output.println("");
        output.println("Body");
        sendDataEnd(output, input);
        sendQuit(output, input);

        Thread.sleep(500);
        assertEquals(1, messages.size());
        Iterator<SmtpMessage> emailIter = messages.iterator();
        SmtpMessage email = (SmtpMessage) emailIter.next();
        assertEquals("Body", email.getBody());
    }
    
    @Test
    public void testMailFromWithInitialReset() 
    	throws IOException, InterruptedException 
    {
        assertConnect(input);
        sendReset(output, input);
        sendMailFrom(FROM_ADDRESS, output, input);
        sendReceiptTo(TO_ADDRESS, output, input);
        sendDataStart(output, input);
        output.println("");
        output.println("Body");
        sendDataEnd(output, input);
        sendQuit(output, input);

        Thread.sleep(500);
        assertEquals(1, messages.size());
        Iterator<SmtpMessage> emailIter = messages.iterator();
        SmtpMessage email = (SmtpMessage) emailIter.next();
        assertEquals("Body", email.getBody());
    }

    @Test
    public void testMailFromWithNoHello() 
    	throws IOException 
    {
    	// HELO command must be the first issued in a session per RFC
        assertConnect(input);
        boolean exceptionThrowed = false;
        try
        {
        	sendMailFrom(FROM_ADDRESS, output, input);
        }
        catch (AssertionFailedError err) {
        	exceptionThrowed = true;
        }
        assertTrue(exceptionThrowed);
    }

    private void assertConnect(BufferedReader input) 
    	throws IOException 
    {
        String response = input.readLine();
        assertNotNull(response);
        assertTrue(response.startsWith("220 "), response);
    }

    private void sendDataEnd(PrintWriter output, BufferedReader input) 
    	throws IOException 
    {
        output.println(".");
        String response = input.readLine();
        assertNotNull(response);
        assertTrue(response.startsWith("250 "), response);
    }

    private void sendDataStart(PrintWriter output, BufferedReader input) 
    	throws IOException 
    {
        output.println("DATA");
        String response = input.readLine();
        assertNotNull(response);
        assertTrue(response.startsWith("354 "), response);
    }

    private void sendExtendedHello(String hostName, PrintWriter output, BufferedReader input) 
    	throws IOException 
    {
        output.println("EHLO " + hostName);
        String response = input.readLine();
        assertNotNull(response);
        assertTrue(response.startsWith("250-"), response);
        do
        {
        	response = input.readLine();
        }
        while (response != null && response.charAt(3) == '-');
    }

    private void sendMailFrom(String fromAddress, PrintWriter output, BufferedReader input) 
    	throws IOException 
    {
        output.println("MAIL FROM:<" + fromAddress  + ">");
        String response = input.readLine();
        assertNotNull(response);
        assertTrue(response.startsWith("250 "), response);
    }

    private void sendQuit(PrintWriter output, BufferedReader input) 
    	throws IOException 
    {
        output.println("QUIT");
        String response = input.readLine();
        assertNotNull(response);
        assertTrue(response.startsWith("221 "), response);
    }

    private void sendReceiptTo(String toAddress, PrintWriter output, BufferedReader input) 
    	throws IOException 
    {
        output.println("RCPT TO:<" + toAddress  + ">");
        String response = input.readLine();
        assertNotNull(response);
        assertTrue(response.startsWith("250 "), response);
    }

    private void sendReset(PrintWriter output, BufferedReader input) 
    	throws IOException 
    {
        output.println("RSET");
        String response = input.readLine();
        assertNotNull(response);
        assertTrue(response.startsWith("250 "), response);
    }
}
