package com.terrawatch.identity;

import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.util.Base64;

import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class KeyConfigTests {

	@Test
	void readsAKeyWithAndWithoutItsFirstAndLastLine() throws Exception {
		String text = Base64.getMimeEncoder().encodeToString(create(2048).getEncoded());
		String file = "-----BEGIN PRIVATE KEY-----\n" + text + "\n-----END PRIVATE KEY-----\n";

		assertThat(read(file)).isEqualTo(read(text)).isEqualTo(read(text.replaceAll("\\s", "")));
	}

	@Test
	void refusesAWeakKey() throws Exception {
		String weak = Base64.getEncoder().encodeToString(create(1024).getEncoded());
		assertThatIllegalStateException().isThrownBy(() -> read(weak)).withMessageContaining("2048");
	}

	private static Object read(String text) {
		return ReflectionTestUtils.invokeMethod(KeyConfig.class, "read", text);
	}

	private static PrivateKey create(int bits) throws Exception {
		KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
		generator.initialize(bits);
		return generator.generateKeyPair().getPrivate();
	}

}
