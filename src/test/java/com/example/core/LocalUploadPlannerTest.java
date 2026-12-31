package com.example.core;

import com.example.core.LocalUploadPlanner.PlannedFile;
import com.example.core.LocalUploadPlanner.PlannedFolder;
import com.example.core.LocalUploadPlanner.UploadPlan;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalUploadPlannerTest {

    @TempDir
    Path tempDir;

    @Test
    void plansMultipleFilesWithTotalBytes() throws IOException {
        Path fileA = tempDir.resolve("a.txt");
        Path fileB = tempDir.resolve("b.txt");
        Files.writeString(fileA, "abc", StandardCharsets.UTF_8);
        Files.writeString(fileB, "12345", StandardCharsets.UTF_8);

        UploadPlan plan = LocalUploadPlanner.plan(List.of(fileA, fileB));

        assertTrue(plan.folders().isEmpty());
        assertEquals(2, plan.files().size());
        assertEquals(8L, plan.totalBytes());
        assertTrue(plan.scanErrors().isEmpty());
        assertNull(plan.files().get(0).parentLocalPath());
        assertNull(plan.files().get(1).parentLocalPath());
    }

    @Test
    void plansNestedFoldersTopDownIncludingEmptyDirectories() throws IOException {
        Path root = tempDir.resolve("projekt");
        Path docs = root.resolve("docs");
        Path emptySub = root.resolve("pusty").resolve("glebszy");
        Files.createDirectories(docs);
        Files.createDirectories(emptySub);

        Path readme = root.resolve("README.md");
        Path spec = docs.resolve("spec.txt");
        Files.writeString(readme, "hello", StandardCharsets.UTF_8);
        Files.writeString(spec, "world!", StandardCharsets.UTF_8);

        UploadPlan plan = LocalUploadPlanner.plan(List.of(root));

        assertEquals(4, plan.folders().size());
        assertEquals(2, plan.files().size());
        assertEquals(11L, plan.totalBytes());
        assertTrue(plan.scanErrors().isEmpty());

        // Root folder must come first with null parentLocalPath.
        PlannedFolder rootFolder = plan.folders().getFirst();
        assertEquals("projekt", rootFolder.name());
        assertNull(rootFolder.parentLocalPath());

        // Every nested folder must appear after its parent.
        for (int i = 0; i < plan.folders().size(); i++) {
            PlannedFolder folder = plan.folders().get(i);
            if (folder.parentLocalPath() != null) {
                int parentIndex = findFolderIndex(plan.folders(), folder.parentLocalPath());
                assertTrue(parentIndex >= 0 && parentIndex < i,
                        "Parent must precede child: " + folder.localPath());
            }
        }

        // Files point to their containing planned folder.
        PlannedFile plannedReadme = plan.files().stream()
                .filter(f -> f.name().equals("README.md"))
                .findFirst()
                .orElseThrow();
        assertEquals(root.toAbsolutePath().normalize(), plannedReadme.parentLocalPath());

        PlannedFile plannedSpec = plan.files().stream()
                .filter(f -> f.name().equals("spec.txt"))
                .findFirst()
                .orElseThrow();
        assertEquals(docs.toAbsolutePath().normalize(), plannedSpec.parentLocalPath());
    }

    @Test
    void deduplicatesOverlappingSelectionsAndKeepsOuterHierarchy() throws IOException {
        Path root = tempDir.resolve("outer");
        Path sub = root.resolve("inner");
        Files.createDirectories(sub);
        Path file = sub.resolve("data.txt");
        Files.writeString(file, "1234", StandardCharsets.UTF_8);

        // Pass inner folder and file before outer folder.
        UploadPlan plan = LocalUploadPlanner.plan(List.of(sub, file, root));

        assertEquals(2, plan.folders().size());
        assertEquals(1, plan.files().size());
        assertEquals(4L, plan.totalBytes());
        assertEquals("outer", plan.folders().getFirst().name());
        assertNull(plan.folders().getFirst().parentLocalPath());
        assertEquals(root.toAbsolutePath().normalize(), plan.folders().get(1).parentLocalPath());
        assertEquals(sub.toAbsolutePath().normalize(), plan.files().getFirst().parentLocalPath());
    }

    @Test
    void recordsErrorForMissingPathAndContinuesScanningValidOnes() throws IOException {
        Path missing = tempDir.resolve("brak.txt");
        Path valid = tempDir.resolve("ok.txt");
        Files.writeString(valid, "ok", StandardCharsets.UTF_8);

        UploadPlan plan = LocalUploadPlanner.plan(List.of(missing, valid));

        assertEquals(1, plan.files().size());
        assertEquals("ok.txt", plan.files().getFirst().name());
        assertEquals(2L, plan.totalBytes());
        assertEquals(1, plan.scanErrors().size());
    }

    private static int findFolderIndex(List<PlannedFolder> folders, Path path) {
        for (int i = 0; i < folders.size(); i++) {
            if (folders.get(i).localPath().equals(path)) {
                return i;
            }
        }
        return -1;
    }
}
