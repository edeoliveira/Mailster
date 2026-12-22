package junit;

import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.asn1.x509.X509Extensions;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mailster.core.crypto.CertificateUtilities;
import org.mailster.core.crypto.CertificateUtilities.DigestAlgorithm;

import javax.security.auth.x500.X500PrivateCredential;
import java.security.Security;
import java.security.cert.X509Certificate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests certificate generation and X.509 extension parsing after the
 * BouncyCastle 1.43 -> 1.70 migration. Exercises the migrated extension
 * factories (getInstance), KeyUsage.hasUsages and SubjectKeyIdentifier code.
 */
public class CertificateUtilitiesTest
{
	@BeforeEach
	protected void setUp() {
		if (Security.getProvider("BC") == null)
			Security.addProvider(new BouncyCastleProvider());
	}

	@Test
	public void testGenerateAndParseCertificates() throws Exception
	{
		X500PrivateCredential root = CertificateUtilities.createRootCredential(
				1024, "CN=Mailster Test Root", "root");
		X500PrivateCredential entity = CertificateUtilities.createEntityCredential(
				1024, root.getPrivateKey(), root.getCertificate(),
				"entity", "CN=Mailster Test Entity", true);

		X509Certificate rootCert = root.getCertificate();
		X509Certificate entityCert = entity.getCertificate();

		// DN / Common Name extraction
		assertEquals("Mailster Test Root", CertificateUtilities.getCN(rootCert));
		assertEquals("Mailster Test Entity", CertificateUtilities.getCN(entityCert));

		// Fingerprint
		String fp = CertificateUtilities.toFingerprint(rootCert, DigestAlgorithm.SHA1);
		assertNotNull(fp);
		assertTrue(fp.length() > 0);
		assertTrue(fp.indexOf(':') >= 0, "fingerprint should be colon-separated hex");

		// Root certificate extensions
		X509Extensions rootExt = CertificateUtilities.getExtensions(rootCert);
		assertNotNull(rootExt);
		assertNotNull(rootExt.getExtension(X509Extensions.BasicConstraints));
		assertNotNull(rootExt.getExtension(X509Extensions.KeyUsage));
		assertNotNull(rootExt.getExtension(X509Extensions.SubjectKeyIdentifier));
		assertNotNull(rootExt.getExtension(X509Extensions.AuthorityKeyIdentifier));

		BasicConstraints rootBC = BasicConstraints.getInstance(
				rootExt.getExtension(X509Extensions.BasicConstraints).getParsedValue());
		assertTrue(rootBC.isCA(), "root certificate must be a CA");

		KeyUsage rootKU = KeyUsage.getInstance(
				rootExt.getExtension(X509Extensions.KeyUsage).getParsedValue());
		assertTrue(rootKU.hasUsages(KeyUsage.keyCertSign));

		// End entity certificate extensions
		X509Extensions entityExt = CertificateUtilities.getExtensions(entityCert);
		assertNotNull(entityExt);

		BasicConstraints entityBC = BasicConstraints.getInstance(
				entityExt.getExtension(X509Extensions.BasicConstraints).getParsedValue());
		assertFalse(entityBC.isCA(), "end entity certificate must not be a CA");

		KeyUsage entityKU = KeyUsage.getInstance(
				entityExt.getExtension(X509Extensions.KeyUsage).getParsedValue());
		assertTrue(entityKU.hasUsages(KeyUsage.digitalSignature));
		assertTrue(entityKU.hasUsages(KeyUsage.keyEncipherment));
	}
}