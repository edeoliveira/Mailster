package junit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import javax.mail.Message;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;

import static org.junit.jupiter.api.Assertions.*;

import org.mailster.core.mail.SmtpMessage;
import org.mailster.core.smtp.MailsterSMTPServer;
import org.mailster.core.smtp.events.SMTPServerAdapter;
import org.mailster.core.smtp.events.SMTPServerEvent;

/**
 * Verifies that concurrent deliveries across multiple connections are neither
 * lost nor duplicated: every message must arrive exactly once, with its own
 * content. Guards against shared mutable state in the event dispatch path.
 */
public class SmtpServerConcurrencyTest
{
    private static final int SMTP_PORT = 1003;
    private static final int MESSAGE_COUNT = 10;

    private MailsterSMTPServer server;
    private final ConcurrentLinkedQueue<SmtpMessage> messages =
        new ConcurrentLinkedQueue<SmtpMessage>();

    @BeforeEach
    protected void setUp() {
        server = new MailsterSMTPServer(SMTP_PORT);
        server.addSMTPServerListener(new SMTPServerAdapter() {
            public void emailReceived(SMTPServerEvent event) {
                messages.add(event.getMessage());
            }
        });
        server.start();
    }

    @AfterEach
    protected void tearDown() {
        server.stop();
    }

    @Test
    public void testConcurrentMessagesAllArrive() throws Exception
    {
        final List<Exception> sendErrors =
            Collections.synchronizedList(new ArrayList<>());

        List<Thread> senders = new ArrayList<>();
        for (int i = 0; i < MESSAGE_COUNT; i++)
        {
            final String subject = "Concurrent-" + i;
            Thread t = new Thread(new Runnable() {
                public void run()
                {
                    try
                    {
                        sendMessage(subject);
                    }
                    catch (Exception e)
                    {
                        sendErrors.add(e);
                    }
                }
            });
            senders.add(t);
        }

        for (Thread t : senders)
            t.start();
        for (Thread t : senders)
            t.join(30000);

        assertTrue(sendErrors.isEmpty(), "send errors: " + sendErrors);

        // Wait until all messages have been dispatched (or time out).
        long deadline = System.currentTimeMillis() + 10000;
        while (messages.size() < MESSAGE_COUNT && System.currentTimeMillis() < deadline)
        {
            Thread.sleep(50);
        }

        assertEquals(MESSAGE_COUNT, messages.size(), "# messages received");

        Set<String> subjects = new HashSet<>();
        for (SmtpMessage m : messages)
        {
            subjects.add(m.getHeaderValue("Subject"));
        }
        Set<String> expected = new HashSet<>();
        for (int i = 0; i < MESSAGE_COUNT; i++)
        {
            expected.add("Concurrent-" + i);
        }
        assertEquals(expected, subjects, "message subjects");
    }

    private void sendMessage(String subject) throws Exception
    {
        Properties props = new Properties();
        props.setProperty("mail.smtp.host", "localhost");
        props.setProperty("mail.smtp.port", String.valueOf(SMTP_PORT));
        Session session = Session.getInstance(props);

        MimeMessage msg = new MimeMessage(session);
        msg.setFrom(new InternetAddress("sender@concurrent.com"));
        msg.setSubject(subject);
        msg.setText("body of " + subject);
        msg.setRecipient(Message.RecipientType.TO,
            new InternetAddress("receiver@concurrent.com"));

        Transport.send(msg);
    }
}