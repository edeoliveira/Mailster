package examples;

import custom.Client;

public class SendAndyTest 
{	
	public static void main(String[] args) throws Exception 
	{
	/*	Properties props = new Properties();
		props.setProperty("mail.smtp.host", "localhost");
		Session session = Session.getInstance(props);

		MimeMessage baseMsg = new MimeMessage(session);
		
		baseMsg.setHeader("Content-Type", "text/plain; charset=utf-8");
		new InternetAddress("andy@qwerty.pl>");
		baseMsg.setHeader("From", "andy@qwerty.pl>");
		baseMsg.setHeader("To", "<andy@qwerty.pl>");
		baseMsg.setHeader("MIME-Version", "1.0");
		baseMsg.setHeader("Content-Transfer-Encoding", "8bit");
		baseMsg.setHeader("X-Mailer", "PHP/5.2.6");
		baseMsg.setText("");
		
        baseMsg.saveChanges();
        Transport.send(baseMsg);*/

		Client client = new Client("localhost", 25);
		client.expect("220");
		client.send("EHLO localhost");
		client.expect("250");
		client.send("MAIL FROM:<andy@qwerty.pl>");
		client.expect("250");
		client.send("RCPT TO:<andy@qwerty.pl>");
		client.expect("250");
		client.send("DATA");
		client.expect("354");
		
		String data = "From: andy@qwerty.pl>\r\n" +
				"Content-Type: text/plain; charset=utf-8\r\n" +
				"MIME-Version: 1.0\r\n" +
				"Content-Transfer-Encoding: 8bit\r\n" +
				"X-Mailer: PHP/5.2.6\r\n\r\n";
		
		client.sendRaw(data + "\r\n.\r\n");
		client.expect("250");
		client.send("QUIT");
		client.expect("221");
		client.close();
	}    
}