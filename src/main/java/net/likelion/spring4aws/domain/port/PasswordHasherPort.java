package net.likelion.spring4aws.domain.port;

public interface PasswordHasherPort {

    String encode(String rawPassword);

    boolean matches(String rawPassword, String encodedPassword);

    boolean upgradeEncoding(String encodedPassword);
}
