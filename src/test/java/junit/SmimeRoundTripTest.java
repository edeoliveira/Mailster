package junit;

import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.CMSAlgorithm;
import org.bouncycastle.cms.SignerInfoGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.cms.jcajce.JceCMSContentEncryptorBuilder;
import org.bouncycastle.cms.jcajce.JceKeyTransRecipientInfoGenerator;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.mail.smime.SMIMEEnveloped;
import org.bouncycastle.mail.smime.SMIMEEnvelopedGenerator;
import org.bouncycastle.mail.smime.SMIMESigned;
import org.bouncycastle.mail.smime.SMIMESignedGenerator;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.OutputEncryptor;
import org.bouncycastle.operator.bc.BcDigestCalculatorProvider;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mailster.core.crypto.CertificateUtilities;
import org.mailster.core.crypto.smime.SmimeUtilities;

import javax.mail.Session;
import javax.mail.internet.MimeBodyPart;
import javax.mail.internet.MimeMessage;
import javax.mail.internet.MimeMultipart;
import javax.security.auth.x500.X500PrivateCredential;
import java.security.Security;
import java.util.Arrays;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Round-trip tests for S/MIME signing and encryption after the
 * BouncyCastle 1.43 -> 1.70 migration. These exercise the migrated
 * SmimeUtilities.isValid / decryptEnvelope code paths, which the existing
 * EncryptedMailTest never invokes at runtime.
 */
public class SmimeRoundTripTest
{
	private static final String CONTENT = "Hello S/MIME migration";

	private X500PrivateCredential root;
	private X500PrivateCredential entity;

	@BeforeEach
	protected void setUp() throws Exception
	{
		if (Security.getProvider("BC") == null)
			Security.addProvider(new BouncyCastleProvider());

		root = CertificateUtilities.createRootCredential(
				1024, "CN=Mailster Test Root", "root");
		entity = CertificateUtilities.createEntityCredential(
				1024, root.getPrivateKey(), root.getCertificate(),
				"entity", "CN=Mailster Test Entity", true);
	}

	private MimeBodyPart buildContent() throws Exception
	{
		Session session = Session.getInstance(new Properties());
		new MimeMessage(session);
		MimeBodyPart mbp = new MimeBodyPart();
		mbp.setText(CONTENT);
		return mbp;
	}

	@Test
	public void testSignThenVerify() throws Exception
	{
		MimeBodyPart mbp = buildContent();

		SMIMESignedGenerator gen = new SMIMESignedGenerator();
		ContentSigner cs = new JcaContentSignerBuilder("SHA1withRSA")
				.setProvider("BC").build(entity.getPrivateKey());
		SignerInfoGenerator sigGen = new JcaSignerInfoGeneratorBuilder(
				new BcDigestCalculatorProvider()).build(cs, entity.getCertificate());
		gen.addSignerInfoGenerator(sigGen);
		gen.addCertificates(new JcaCertStore(Arrays.asList(
				entity.getCertificate(), root.getCertificate())));

		MimeMultipart signed = gen.generate(mbp);

		SMIMESigned signedData = new SMIMESigned(signed);
		assertTrue(SmimeUtilities.isValid(signedData, root.getCertificate()),
				"signature should verify against the root certificate");
	}

	@Test
	public void testEncryptThenDecrypt() throws Exception
	{
		MimeBodyPart mbp = buildContent();

		SMIMEEnvelopedGenerator gen = new SMIMEEnvelopedGenerator();
		gen.addRecipientInfoGenerator(new JceKeyTransRecipientInfoGenerator(
				entity.getCertificate()).setProvider("BC"));
		OutputEncryptor encryptor = new JceCMSContentEncryptorBuilder(
				CMSAlgorithm.AES256_CBC).setProvider("BC").build();
		MimeBodyPart encrypted = gen.generate(mbp, encryptor);

		SMIMEEnveloped enveloped = new SMIMEEnveloped(encrypted);
		MimeBodyPart decrypted = SmimeUtilities.decryptEnvelope(
				enveloped, entity.getPrivateKey(), entity.getCertificate());

		assertNotNull(decrypted, "decrypted body part should not be null");

		Object content = decrypted.getContent();
		String text;
		if (content instanceof String)
			text = (String) content;
		else if (content instanceof byte[])
			text = new String((byte[]) content);
		else
			text = String.valueOf(content);

		assertEquals(CONTENT, text);
	}
}