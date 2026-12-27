package com.example.google;

import com.example.core.exception.AccountNotAuthorizedException;
import com.example.model.AccountId;
import com.google.api.client.auth.oauth2.Credential;
import com.google.api.client.extensions.java6.auth.oauth2.AuthorizationCodeInstalledApp;
import com.google.api.client.extensions.jetty.auth.oauth2.LocalServerReceiver;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeFlow;
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.util.store.FileDataStoreFactory;
import com.google.api.services.drive.Drive;
import com.google.api.services.drive.DriveScopes;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class GoogleAuthService {
    public static final String DEFAULT_APPLICATION_NAME = "gui.gle-drive";
    public static final Path DEFAULT_CREDENTIALS_PATH = Path.of("credentials.json");
    public static final Path DEFAULT_TOKENS_DIR = Path.of("tokens");
    public static final List<String> DEFAULT_SCOPES = List.of(DriveScopes.DRIVE);

    private static final JsonFactory JSON_FACTORY = GsonFactory.getDefaultInstance();

    private final String applicationName;
    private final Path credentialsPath;
    private final Path tokensDir;
    private final List<String> scopes;
    private final NetHttpTransport httpTransport;
    private GoogleAuthorizationCodeFlow flow;

    public GoogleAuthService() {
        this(DEFAULT_APPLICATION_NAME, DEFAULT_CREDENTIALS_PATH, DEFAULT_TOKENS_DIR, DEFAULT_SCOPES);
    }

    public GoogleAuthService(String applicationName, Path credentialsPath, Path tokensDir, List<String> scopes) {
        this.applicationName = Objects.requireNonNull(applicationName, "applicationName must not be null");
        this.credentialsPath = Objects.requireNonNull(credentialsPath, "credentialsPath must not be null");
        this.tokensDir = Objects.requireNonNull(tokensDir, "tokensDir must not be null");
        this.scopes = List.copyOf(Objects.requireNonNull(scopes, "scopes must not be null"));
        this.httpTransport = createHttpTransport();
    }

    public synchronized Credential authorize(AccountId accountId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        try {
            GoogleAuthorizationCodeFlow authFlow = getOrCreateFlow();
            Credential existing = authFlow.loadCredential(accountId.value());
            if (existing != null && existing.getRefreshToken() != null) {
                return existing;
            }
            if (existing != null && (existing.getExpiresInSeconds() == null || existing.getExpiresInSeconds() > 60)) {
                return existing;
            }

            LocalServerReceiver receiver = new LocalServerReceiver.Builder()
                    .setHost("127.0.0.1")
                    .setPort(-1)
                    .build();
            try {
                return new AuthorizationCodeInstalledApp(authFlow, receiver).authorize(accountId.value());
            } finally {
                receiver.stop();
            }
        } catch (AccountNotAuthorizedException e) {
            throw e;
        } catch (IOException e) {
            throw new AccountNotAuthorizedException(
                    "OAuth2 authorization failed for account: " + accountId.value(), e);
        }
    }

    public synchronized Optional<Credential> loadExistingCredential(AccountId accountId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        try {
            Credential credential = getOrCreateFlow().loadCredential(accountId.value());
            return Optional.ofNullable(credential);
        } catch (IOException e) {
            throw new AccountNotAuthorizedException(
                    "Failed to load stored OAuth2 token for account: " + accountId.value(), e);
        }
    }

    public boolean isAuthorized(AccountId accountId) {
        return loadExistingCredential(accountId).isPresent();
    }

    public synchronized void revokeLocalToken(AccountId accountId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        try {
            getOrCreateFlow().getCredentialDataStore().delete(accountId.value());
        } catch (IOException e) {
            throw new AccountNotAuthorizedException(
                    "Failed to delete stored OAuth2 token for account: " + accountId.value(), e);
        }
    }

    public Drive buildDriveClient(AccountId accountId) {
        Credential credential = authorize(accountId);
        return new Drive.Builder(httpTransport, JSON_FACTORY, credential)
                .setApplicationName(applicationName)
                .build();
    }

    public Path credentialsPath() {
        return credentialsPath;
    }

    public Path tokensDir() {
        return tokensDir;
    }

    private GoogleAuthorizationCodeFlow getOrCreateFlow() throws IOException {
        if (flow != null) {
            return flow;
        }
        GoogleClientSecrets clientSecrets = loadClientSecrets();
        Files.createDirectories(tokensDir);
        FileDataStoreFactory dataStoreFactory = new FileDataStoreFactory(tokensDir.toFile());
        flow = new GoogleAuthorizationCodeFlow.Builder(httpTransport, JSON_FACTORY, clientSecrets, scopes)
                .setDataStoreFactory(dataStoreFactory)
                .setAccessType("offline")
                .build();
        return flow;
    }

    private GoogleClientSecrets loadClientSecrets() throws IOException {
        try (InputStream in = openCredentialsStream()) {
            return GoogleClientSecrets.load(JSON_FACTORY, new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    private InputStream openCredentialsStream() throws IOException {
        if (Files.isRegularFile(credentialsPath)) {
            return Files.newInputStream(credentialsPath);
        }
        InputStream classpathStream = GoogleAuthService.class.getResourceAsStream("/" + credentialsPath.getFileName());
        if (classpathStream != null) {
            return classpathStream;
        }
        throw new AccountNotAuthorizedException(
                "Missing OAuth2 client secrets file: " + credentialsPath.toAbsolutePath()
                        + ". Download credentials.json from Google Cloud Console (OAuth 2.0 Desktop App) "
                        + "and place it in the project root directory.");
    }

    private static NetHttpTransport createHttpTransport() {
        try {
            return GoogleNetHttpTransport.newTrustedTransport();
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("Failed to initialize Google HTTP transport", e);
        }
    }
}
