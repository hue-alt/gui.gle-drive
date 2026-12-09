package com.example.core;

import com.example.cli.CommandChecker;
import com.example.cli.CommandParser;
import com.example.cli.ParsedLine;
import com.example.model.AccountId;
import com.example.model.ItemId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DriveSessionTest {

    @Test
    void startsAtRootWithEmptyNavigationHistory() {
        AccountId accountId = new AccountId("acc-1");
        DriveSession session = new DriveSession(accountId);
        assertEquals(accountId, session.getAccountId());
        assertEquals(ItemId.root(), session.getCurrentFolderId());
        assertEquals(DriveSection.MYSECTION, session.getActiveSection());
        assertFalse(session.canGoBack());
        assertFalse(session.canGoForward());
        assertFalse(session.goBack());
        assertFalse(session.goForward());
    }

    @Test
    void navigatesIntoFoldersBackAndForward() {
        DriveSession session = new DriveSession(new AccountId("acc-1"));
        ItemId studies = new ItemId("folder-studies");
        ItemId java = new ItemId("folder-java");
        session.enterFolder(studies);
        session.enterFolder(java);

        assertEquals(java, session.getCurrentFolderId());
        assertTrue(session.canGoBack());
        assertFalse(session.canGoForward());

        boolean wentBackFirst = session.goBack();
        boolean wentBackSecond = session.goBack();

        assertTrue(wentBackFirst);
        assertTrue(wentBackSecond);
        assertEquals(ItemId.root(), session.getCurrentFolderId());
        assertFalse(session.canGoBack());
        assertTrue(session.canGoForward());

        boolean wentForward = session.goForward();
        assertTrue(wentForward);
        assertEquals(studies, session.getCurrentFolderId());
        assertTrue(session.canGoBack());
        assertTrue(session.canGoForward());
    }

    @Test
    void clearsForwardHistoryWhenEnteringNewFolderAfterBack() {
        DriveSession session = new DriveSession(new AccountId("acc-1"));
        ItemId studies = new ItemId("folder-studies");
        ItemId java = new ItemId("folder-java");
        ItemId photos = new ItemId("folder-photos");
        session.enterFolder(studies);
        session.enterFolder(java);
        session.goBack();

        session.enterFolder(photos);
        assertEquals(photos, session.getCurrentFolderId());
        assertFalse(session.canGoForward());
        assertTrue(session.canGoBack());

        session.goBack();
        assertEquals(studies, session.getCurrentFolderId());
    }

    @Test
    void ignoresEnteringSameFolderAndSwitchesSections() {
        DriveSession session = new DriveSession(new AccountId("acc-1"));
        ItemId projects = new ItemId("folder-projects");
        session.enterFolder(projects);

        session.enterFolder(projects);
        session.switchSection(DriveSection.STARRED);
        session.setSearchQuery("raport");

        assertEquals(projects, session.getCurrentFolderId());
        assertEquals(DriveSection.STARRED, session.getActiveSection());
        assertEquals("raport", session.getSearchQuery());
        assertTrue(session.goBack());
        assertEquals(ItemId.root(), session.getCurrentFolderId());
    }

    @Test
    void integratesCommandParserWithDriveSessionNavigation() {
        CommandParser parser = new CommandParser();
        DriveSession session = new DriveSession(new AccountId("acc-1"));

        ParsedLine cdCommand = parser.parse("cd \"Projekty Java\"");
        if (cdCommand.command() == CommandChecker.CD) {
            session.enterFolder(new ItemId(cdCommand.arguments().getFirst()));
        }
        ParsedLine searchCommand = parser.parse("search faktura");
        if (searchCommand.command() == CommandChecker.SEARCH) {
            session.setSearchQuery(searchCommand.arguments().getFirst());
        }
        ParsedLine backCommand = parser.parse("back");
        if (backCommand.command() == CommandChecker.BACK) {
            session.goBack();
        }

        assertEquals(ItemId.root(), session.getCurrentFolderId());
        assertEquals("faktura", session.getSearchQuery());
        assertTrue(session.canGoForward());
    }
}
