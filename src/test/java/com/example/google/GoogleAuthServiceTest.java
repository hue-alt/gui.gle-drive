package com.example.google;

import com.example.core.exception.AccountNotAuthorizedException;
import com.example.model.AccountId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;

class GoogleAuthServiceTest {

    @Test
    void throwsWhenCredentialsFileIsMissing(@TempDir Path tempDir) {
        GoogleAuthService authService = new GoogleAuthService(
                "gui.gle-drive-test",
                tempDir.resolve("missing-credentials.json"),
                tempDir.resolve("tokens"),
                GoogleAuthService.DEFAULT_SCOPES
        );

        assertThrows(AccountNotAuthorizedException.class,
                () -> authService.authorize(new AccountId("test-account")));
    }
}
