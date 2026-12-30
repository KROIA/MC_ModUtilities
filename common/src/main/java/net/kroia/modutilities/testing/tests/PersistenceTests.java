package net.kroia.modutilities.testing.tests;

import net.kroia.modutilities.NbtCompat;
import net.kroia.modutilities.TimerMillis;
import net.kroia.modutilities.persistence.ChunkedNBT;
import net.kroia.modutilities.persistence.DataPersistence;
import net.kroia.modutilities.persistence.NBTFileParser;
import net.kroia.testkit.TestCategory;
import net.kroia.testkit.TestResult;
import net.kroia.testkit.TestSuite;
import net.kroia.modutilities.testing.categories.ModUtilitiesTestCategories;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public class PersistenceTests extends TestSuite {

    @Override
    public TestCategory getCategory() {
        return ModUtilitiesTestCategories.PERSISTENCE;
    }

    @Override
    public boolean needsGame() {
        return false; // passes offline in gradlew :common:test
    }

    @Override
    public void registerTests() {
        // NBTFileParser tests
        addTest("nbtfileparser_max_nbt_size", this::testNBTFileParserMaxNbtSize);
        addTest("nbtfileparser_max_nbt_size_invalid", this::testNBTFileParserMaxNbtSizeInvalid);

        // Uncompressed size tests
        addTest("uncompressed_size_nonempty", this::testUncompressedSizeNonEmpty);
        addTest("uncompressed_size_empty_vs_nonempty", this::testUncompressedSizeEmptyVsNonEmpty);

        // Regression tests
        addTest("DataPersistence_saveDataCompoundList_manyElements", this::testSaveDataCompoundListManyElements);

        // Crash-safe chunked save
        addTest("DataPersistence_chunkedSave_replacesAndCleansUp", this::testChunkedSaveReplacesAndCleansUp);
        addTest("DataPersistence_chunkedLoad_recoversOldFolder", this::testChunkedLoadRecoversOldFolder);
        addTest("DataPersistence_chunkedLoad_ignoresTempFolder", this::testChunkedLoadIgnoresTempFolder);
        addTest("DataPersistence_chunked_dottedNamesRoundTrip", this::testChunkedDottedNamesRoundTrip);

        // Unreadable saves must never look like partial or empty data (BS-378)
        addTest("DataPersistence_chunkedLoad_damagedChunkGivesNull", this::testChunkedLoadDamagedChunkGivesNull);
        addTest("DataPersistence_chunkedLoad_missingAndEmptyAreEmpty", this::testChunkedLoadMissingAndEmptyAreEmpty);
        addTest("DataPersistence_chunkedLoad_numericChunkOrder", this::testChunkedLoadNumericChunkOrder);
        addTest("DataPersistence_chunkedLoad_gapInNumbersGivesNull", this::testChunkedLoadGapInNumbersGivesNull);
        addTest("DataPersistence_chunkedLoad_missingChunkGivesNull", this::testChunkedLoadMissingChunkGivesNull);
        addTest("DataPersistence_chunkedLoad_withoutChunkCountLoads", this::testChunkedLoadWithoutChunkCountLoads);

        // Timer save/load regression tests (Issue #15)
        addTest("timer_save_load_preserves_isRunning", this::testTimerSaveLoadPreservesIsRunning);
        addTest("timer_save_load_stopped_stays_stopped", this::testTimerSaveLoadStoppedStaysStopped);
        addTest("timer_save_load_backward_compat", this::testTimerSaveLoadBackwardCompat);
    }

    // ========================================================================
    // NBTFileParser tests
    // ========================================================================

    private TestResult testNBTFileParserMaxNbtSize() {
        long originalMax = NBTFileParser.getMaxNbtSize();
        try {
            NBTFileParser.setMaxNbtSize(4_194_304L); // 4 MB
            long newMax = NBTFileParser.getMaxNbtSize();
            return assertEquals("Max NBT size should be updated to 4 MB", 4_194_304L, newMax);
        } finally {
            // Restore the original value to avoid side effects on other tests
            NBTFileParser.setMaxNbtSize(originalMax);
        }
    }

    private TestResult testNBTFileParserMaxNbtSizeInvalid() {
        return assertThrows(
                "setMaxNbtSize(0) should throw IllegalArgumentException",
                IllegalArgumentException.class,
                () -> NBTFileParser.setMaxNbtSize(0));
    }

    // ========================================================================
    // Uncompressed size tests (NBTFileParser and ChunkedNBT)
    // ========================================================================

    private TestResult testUncompressedSizeNonEmpty() {
        CompoundTag tag = new CompoundTag();
        tag.putString("key", "value");
        long size = NBTFileParser.getUncompressedSize(tag);
        return assertTrue("Uncompressed size of non-empty tag should be > 0", size > 0);
    }

    private TestResult testUncompressedSizeEmptyVsNonEmpty() {
        CompoundTag emptyTag = new CompoundTag();
        CompoundTag fullTag = new CompoundTag();
        fullTag.putString("name", "test");
        fullTag.putInt("count", 42);
        fullTag.putLong("timestamp", 1000000L);

        long emptySize = ChunkedNBT.getUncompressedSize(emptyTag);
        long fullSize = ChunkedNBT.getUncompressedSize(fullTag);

        return assertTrue("Non-empty tag should be larger than empty tag", fullSize > emptySize);
    }

    // ========================================================================
    // Regression tests
    // ========================================================================

    /**
     * N10 regression: saveDataCompoundList handles large lists correctly.
     * Creates 150 small CompoundTag elements, saves them via chunked persistence,
     * reads them back, and verifies every element is preserved.
     */
    private TestResult testSaveDataCompoundListManyElements() {
        final int elementCount = 150;
        Path tempDir;
        try {
            tempDir = Files.createTempDirectory("modutil_test_chunked");
        } catch (IOException e) {
            return fail("Failed to create temp directory: " + e.getMessage());
        }

        try {
            DataPersistence persistence = new DataPersistence(
                    DataPersistence.JsonFormat.COMPACT,
                    DataPersistence.NbtFormat.UNCOMPRESSED,
                    Path.of("")
            );
            persistence.setLevelSavePath(tempDir);
            // Suppress debug/warn output during test
            persistence.debugLogger = null;
            persistence.warnLogger = null;

            // Build a ListTag with many small CompoundTag elements
            ListTag dataList = new ListTag();
            for (int i = 0; i < elementCount; i++) {
                CompoundTag entry = new CompoundTag();
                entry.putInt("index", i);
                entry.putString("label", "item_" + i);
                dataList.add(entry);
            }

            Path filePath = tempDir.resolve("test_list.nbt");
            boolean saved = persistence.saveDataCompoundList(filePath, dataList);
            if (!saved) {
                return fail("saveDataCompoundList returned false");
            }

            // Read back
            ListTag loaded = persistence.readDataCompoundList(filePath);
            if (loaded == null) {
                return fail("readDataCompoundList returned null");
            }
            if (loaded.size() != elementCount) {
                return fail("Expected " + elementCount + " elements, got " + loaded.size());
            }

            // Verify each element
            for (int i = 0; i < elementCount; i++) {
                CompoundTag tag = NbtCompat.getCompound(loaded, i);
                int idx = NbtCompat.getInt(tag, "index");
                if (idx != i) {
                    return fail("Element " + i + " has wrong index: " + idx);
                }
                String label = NbtCompat.getString(tag, "label");
                if (!label.equals("item_" + i)) {
                    return fail("Element " + i + " has wrong label: " + label);
                }
            }

            return pass("All " + elementCount + " elements survived save/load roundtrip");
        } finally {
            // Clean up temp files
            try {
                try (var walk = Files.walk(tempDir)) {
                    walk.sorted(java.util.Comparator.reverseOrder())
                            .forEach(p -> {
                                try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                            });
                }
            } catch (IOException ignored) {}
        }
    }

    // ========================================================================
    // Crash-safe chunked save
    // ========================================================================

    private static DataPersistence quietPersistence(Path dir) {
        DataPersistence persistence = new DataPersistence(
                DataPersistence.JsonFormat.COMPACT, DataPersistence.NbtFormat.UNCOMPRESSED, Path.of(""));
        persistence.setLevelSavePath(dir);
        persistence.debugLogger = null;
        persistence.warnLogger = null;
        return persistence;
    }

    private static ListTag markerList(int marker, int count) {
        ListTag list = new ListTag();
        for (int i = 0; i < count; i++) {
            CompoundTag entry = new CompoundTag();
            entry.putInt("marker", marker);
            list.add(entry);
        }
        return list;
    }

    /** -1 if the list is empty or mixed, else the common marker. */
    private static int markerOf(ListTag list) {
        if (list.isEmpty()) return -1;
        int marker = NbtCompat.getInt(NbtCompat.getCompound(list, 0), "marker");
        for (int i = 1; i < list.size(); i++)
            if (NbtCompat.getInt(NbtCompat.getCompound(list, i), "marker") != marker) return -1;
        return marker;
    }

    /** Task #137: dotted names keep their dots ("a.b" is not "a"); only a trailing ".nbt" is dropped. */
    private TestResult testChunkedDottedNamesRoundTrip() {
        Path dir;
        try { dir = Files.createTempDirectory("modutil_test_dotted"); }
        catch (IOException e) { return fail("Failed to create temp directory: " + e.getMessage()); }
        try {
            DataPersistence persistence = quietPersistence(dir);
            if (!persistence.saveDataCompoundList(dir.resolve("a.b"), markerList(1, 2))) return fail("save a.b returned false");
            if (!persistence.saveDataCompoundList(dir.resolve("a.nbt"), markerList(2, 3))) return fail("save a.nbt returned false");
            if (!Files.isDirectory(dir.resolve("a.b")) || !Files.isDirectory(dir.resolve("a")))
                return fail("Expected folders a.b and a");
            if (markerOf(persistence.readDataCompoundList(dir.resolve("a.b"))) != 1) return fail("a.b did not read back its own data");
            if (markerOf(persistence.readDataCompoundList(dir.resolve("a"))) != 2) return fail("a did not read back a.nbt data");

            Path mapDir = dir.resolve("map");
            if (!persistence.saveDataCompoundListMap(mapDir, Map.of("x.y", markerList(5, 1), "x", markerList(6, 1))))
                return fail("map save returned false");
            var map = persistence.readDataCompoundListMap(mapDir);
            if (map.size() != 2 || markerOf(map.get("x.y")) != 5 || markerOf(map.get("x")) != 6)
                return fail("Map should round-trip keys x.y and x, got " + map.keySet());
            return pass("Dotted names round-trip");
        } finally {
            deleteTree(dir);
        }
    }

    private static void deleteTree(Path dir) {
        try (var walk = Files.walk(dir)) {
            walk.sorted(java.util.Comparator.reverseOrder())
                    .forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) {} });
        } catch (IOException ignored) {}
    }

    /** A second save replaces the data and leaves no list.tmp / list.old folders or chunk .tmp files. */
    private TestResult testChunkedSaveReplacesAndCleansUp() {
        Path dir;
        try { dir = Files.createTempDirectory("modutil_test_swap"); }
        catch (IOException e) { return fail("Failed to create temp directory: " + e.getMessage()); }
        try {
            DataPersistence persistence = quietPersistence(dir);
            Path file = dir.resolve("list.nbt");
            if (!persistence.saveDataCompoundList(file, markerList(1, 20))) return fail("first save returned false");
            if (!persistence.saveDataCompoundList(file, markerList(2, 5))) return fail("second save returned false");

            ListTag loaded = persistence.readDataCompoundList(file);
            if (loaded.size() != 5 || markerOf(loaded) != 2)
                return fail("Expected 5 entries with marker 2, got " + loaded.size() + " / marker " + markerOf(loaded));
            if (Files.exists(dir.resolve("list.tmp")) || Files.exists(dir.resolve("list.old")))
                return fail("list.tmp or list.old left behind");
            try (var files = Files.list(dir.resolve("list"))) {
                if (files.anyMatch(p -> !p.getFileName().toString().endsWith(".nbt")))
                    return fail("non-chunk file left in list/");
            }
            return pass("Chunked save replaced the data and cleaned up");
        } catch (IOException e) {
            return fail("I/O error: " + e.getMessage());
        } finally {
            deleteTree(dir);
        }
    }

    /** Crash between "list -> list.old" and "list.tmp -> list": only list.old exists, load must return it. */
    private TestResult testChunkedLoadRecoversOldFolder() {
        Path dir;
        try { dir = Files.createTempDirectory("modutil_test_recover"); }
        catch (IOException e) { return fail("Failed to create temp directory: " + e.getMessage()); }
        try {
            DataPersistence persistence = quietPersistence(dir);
            Path file = dir.resolve("list.nbt");
            Path mapDir = dir.resolve("map");
            if (!persistence.saveDataCompoundList(file, markerList(7, 3))) return fail("save returned false");
            if (!persistence.saveDataCompoundList(mapDir.resolve("entry"), markerList(7, 3))) return fail("map save returned false");
            Files.move(dir.resolve("list"), dir.resolve("list.old"));
            Files.move(mapDir.resolve("entry"), mapDir.resolve("entry.old"));

            ListTag loaded = persistence.readDataCompoundList(file);
            if (loaded.size() != 3 || markerOf(loaded) != 7)
                return fail("Expected old data (3 x marker 7), got " + loaded.size() + " / marker " + markerOf(loaded));
            var map = persistence.readDataCompoundListMap(mapDir);
            if (map.size() != 1 || !map.containsKey("entry") || markerOf(map.get("entry")) != 7)
                return fail("Map load should return old data under key 'entry', got " + map.keySet());

            // The next save restores and then replaces it cleanly
            if (!persistence.saveDataCompoundList(file, markerList(8, 2))) return fail("save after crash returned false");
            if (Files.exists(dir.resolve("list.old"))) return fail("list.old left behind after save");
            return assertEquals("Save after crash writes new data", 8, markerOf(persistence.readDataCompoundList(file)));
        } catch (IOException e) {
            return fail("I/O error: " + e.getMessage());
        } finally {
            deleteTree(dir);
        }
    }

    /** Crash while writing list.tmp: load ignores it (also in a list map) and returns the live data. */
    private TestResult testChunkedLoadIgnoresTempFolder() {
        Path dir;
        try { dir = Files.createTempDirectory("modutil_test_stale"); }
        catch (IOException e) { return fail("Failed to create temp directory: " + e.getMessage()); }
        try {
            DataPersistence persistence = quietPersistence(dir);
            Path file = dir.resolve("list.nbt");
            if (!persistence.saveDataCompoundList(file, markerList(3, 4))) return fail("save returned false");
            if (!persistence.saveDataCompoundList(dir.resolve("other.nbt"), markerList(9, 6))) return fail("save returned false");
            Files.move(dir.resolve("other"), dir.resolve("list.tmp")); // stale half-written save

            ListTag loaded = persistence.readDataCompoundList(file);
            if (loaded.size() != 4 || markerOf(loaded) != 3)
                return fail("Expected live data (4 x marker 3), got " + loaded.size() + " / marker " + markerOf(loaded));
            var map = persistence.readDataCompoundListMap(dir);
            if (map.size() != 1 || markerOf(map.get("list")) != 3)
                return fail("Map load should only see 'list' with live data, got " + map.keySet());

            if (!persistence.saveDataCompoundList(file, markerList(4, 1))) return fail("next save returned false");
            return assertFalse("Next save removes the stale temp folder", Files.exists(dir.resolve("list.tmp")));
        } catch (IOException e) {
            return fail("I/O error: " + e.getMessage());
        } finally {
            deleteTree(dir);
        }
    }

    /** BS-378: one bad chunk (garbage, or no "data") gives null for list and map, and no file is touched. */
    private TestResult testChunkedLoadDamagedChunkGivesNull() {
        Path dir;
        try { dir = Files.createTempDirectory("modutil_test_damaged"); }
        catch (IOException e) { return fail("Failed to create temp directory: " + e.getMessage()); }
        try {
            DataPersistence persistence = quietPersistence(dir);
            persistence.errorLogger = null; // the errors are expected
            Path mapDir = dir.resolve("map");
            if (!persistence.saveDataCompoundList(mapDir.resolve("good"), markerList(2, 3))
                    || !writeChunk(persistence, mapDir.resolve("bad"), 0, 1)
                    || !writeChunk(persistence, mapDir.resolve("bad"), 1, 1))
                return fail("save returned false");
            Path chunk = mapDir.resolve("bad").resolve("chunk_1.nbt");
            ListTag both = persistence.readDataCompoundList(mapDir.resolve("bad"));
            if (both == null || both.size() != 6 || markerOf(both) != 1) return fail("Both chunks should read, got " + both);

            CompoundTag noData = new CompoundTag();
            noData.putInt("other", 1);
            for (boolean garbage : new boolean[]{true, false}) {
                if (garbage) Files.write(chunk, new byte[]{1, 2, 3, 4, 5});
                else if (!persistence.saveDataCompound(chunk, noData)) return fail("save of chunk without data failed");
                String kind = garbage ? "garbage chunk" : "chunk without data";
                Map<Path, String> before = snapshot(dir);
                if (persistence.readDataCompoundList(mapDir.resolve("bad")) != null) return fail(kind + ": list should be null");
                if (persistence.readDataCompoundListMap(mapDir) != null) return fail(kind + ": map should be null");
                if (!before.equals(snapshot(dir))) return fail(kind + ": files changed by reading");
            }
            return pass("Damaged chunk gives null and leaves the files alone");
        } catch (IOException e) {
            return fail("I/O error: " + e.getMessage());
        } finally {
            deleteTree(dir);
        }
    }

    /** Every file below {@code dir} with its bytes. */
    private static Map<Path, String> snapshot(Path dir) throws IOException {
        Map<Path, String> files = new HashMap<>();
        try (var walk = Files.walk(dir)) {
            for (Path file : walk.filter(Files::isRegularFile).toList())
                files.put(file, Arrays.toString(Files.readAllBytes(file)));
        }
        return files;
    }

    /** A never-saved folder and a saved empty list are empty, not an error. */
    private TestResult testChunkedLoadMissingAndEmptyAreEmpty() {
        Path dir;
        try { dir = Files.createTempDirectory("modutil_test_empty"); }
        catch (IOException e) { return fail("Failed to create temp directory: " + e.getMessage()); }
        try {
            DataPersistence persistence = quietPersistence(dir);
            persistence.errorLogger = null; // "Folder does not exist" is expected
            ListTag missing = persistence.readDataCompoundList(dir.resolve("missing"));
            if (missing == null || !missing.isEmpty()) return fail("Missing list folder should give an empty list");
            var missingMap = persistence.readDataCompoundListMap(dir.resolve("missingMap"));
            if (missingMap == null || !missingMap.isEmpty()) return fail("Missing map folder should give an empty map");

            Path mapDir = dir.resolve("map");
            if (!persistence.saveDataCompoundListMap(mapDir, Map.of("empty", new ListTag()))) return fail("save returned false");
            var map = persistence.readDataCompoundListMap(mapDir);
            if (map == null || map.size() != 1 || map.get("empty") == null || !map.get("empty").isEmpty())
                return fail("Saved empty list should round-trip, got " + map);
            return pass("Missing and empty saves are empty");
        } finally {
            deleteTree(dir);
        }
    }

    /** Writes chunk_[number].nbt with 3 marker entries and no chunk count, like older versions did. */
    private static boolean writeChunk(DataPersistence persistence, Path folder, int number, int marker) throws IOException {
        Files.createDirectories(folder);
        CompoundTag chunk = new CompoundTag();
        chunk.put("data", markerList(marker, 3));
        return persistence.saveDataCompound(folder.resolve("chunk_" + number + ".nbt"), chunk);
    }

    /** Entries so large that each one gets its own chunk file. */
    private static ListTag oneChunkPerEntry(int count) {
        ListTag list = new ListTag();
        for (int i = 0; i < count; i++) {
            CompoundTag entry = new CompoundTag();
            entry.putInt("marker", i);
            entry.putByteArray("payload", new byte[1_100_000]);
            list.add(entry);
        }
        return list;
    }

    /** MU-213: chunk_10 and chunk_11 come after chunk_9, not after chunk_1. */
    private TestResult testChunkedLoadNumericChunkOrder() {
        Path dir;
        try { dir = Files.createTempDirectory("modutil_test_order"); }
        catch (IOException e) { return fail("Failed to create temp directory: " + e.getMessage()); }
        try {
            DataPersistence persistence = quietPersistence(dir);
            Path mapDir = dir.resolve("map");
            if (!persistence.saveDataCompoundList(mapDir.resolve("big"), oneChunkPerEntry(12))) return fail("save returned false");
            if (!Files.exists(mapDir.resolve("big").resolve("chunk_11.nbt"))) return fail("Expected 12 chunk files");
            ListTag loaded = persistence.readDataCompoundList(mapDir.resolve("big"));
            var map = persistence.readDataCompoundListMap(mapDir);
            if (loaded == null || loaded.size() != 12 || map == null) return fail("Expected 12 entries, got null or fewer");
            for (int i = 0; i < 12; i++) {
                if (NbtCompat.getInt(NbtCompat.getCompound(loaded, i), "marker") != i
                        || NbtCompat.getInt(NbtCompat.getCompound(map.get("big"), i), "marker") != i)
                    return fail("Entry " + i + " is out of order");
            }
            return pass("12 chunks kept their order");
        } finally {
            deleteTree(dir);
        }
    }

    /** BS-378: saves without a chunk count still reveal a missing first or middle chunk. */
    private TestResult testChunkedLoadGapInNumbersGivesNull() {
        Path dir;
        try { dir = Files.createTempDirectory("modutil_test_gap"); }
        catch (IOException e) { return fail("Failed to create temp directory: " + e.getMessage()); }
        try {
            DataPersistence persistence = quietPersistence(dir);
            persistence.errorLogger = null; // the errors are expected
            for (int[] numbers : new int[][]{{0, 2}, {1, 2}}) {
                Path mapDir = dir.resolve("map" + numbers[0]);
                for (int number : numbers)
                    if (!writeChunk(persistence, mapDir.resolve("list"), number, 1)) return fail("save returned false");
                String kind = "chunks " + Arrays.toString(numbers);
                if (persistence.readDataCompoundList(mapDir.resolve("list")) != null) return fail(kind + ": list should be null");
                if (persistence.readDataCompoundListMap(mapDir) != null) return fail(kind + ": map should be null");
            }
            return pass("A gap in the chunk numbers gives null");
        } catch (IOException e) {
            return fail("I/O error: " + e.getMessage());
        } finally {
            deleteTree(dir);
        }
    }

    /** BS-378: the stored chunk count reveals any missing (also the last) or surplus chunk file. */
    private TestResult testChunkedLoadMissingChunkGivesNull() {
        Path dir;
        try { dir = Files.createTempDirectory("modutil_test_missing"); }
        catch (IOException e) { return fail("Failed to create temp directory: " + e.getMessage()); }
        try {
            DataPersistence persistence = quietPersistence(dir);
            persistence.errorLogger = null; // the errors are expected
            Path mapDir = dir.resolve("map");
            Path folder = mapDir.resolve("list");
            for (String change : new String[]{"-chunk_1", "-chunk_2", "-chunk_0", "+chunk_3"}) {
                if (!persistence.saveDataCompoundList(folder, oneChunkPerEntry(3))) return fail("save returned false");
                Path file = folder.resolve(change.substring(1) + ".nbt");
                if (change.startsWith("-")) Files.delete(file);
                else Files.copy(folder.resolve("chunk_2.nbt"), file);
                if (persistence.readDataCompoundList(folder) != null) return fail(change + ": list should be null");
                if (persistence.readDataCompoundListMap(mapDir) != null) return fail(change + ": map should be null");
            }
            return pass("Missing and surplus chunk files give null");
        } catch (IOException e) {
            return fail("I/O error: " + e.getMessage());
        } finally {
            deleteTree(dir);
        }
    }

    /** Saves of older versions load without a chunk count; foreign files do not count as chunks. */
    private TestResult testChunkedLoadWithoutChunkCountLoads() {
        Path dir;
        try { dir = Files.createTempDirectory("modutil_test_nocount"); }
        catch (IOException e) { return fail("Failed to create temp directory: " + e.getMessage()); }
        try {
            DataPersistence persistence = quietPersistence(dir);
            persistence.errorLogger = null;
            Path folder = dir.resolve("list");
            if (!writeChunk(persistence, folder, 0, 1) || !writeChunk(persistence, folder, 1, 1)) return fail("save returned false");
            Files.write(folder.resolve("chunk_0 - copy.nbt"), new byte[]{1, 2, 3});
            ListTag loaded = persistence.readDataCompoundList(folder);
            if (loaded == null || loaded.size() != 6 || markerOf(loaded) != 1) return fail("Expected 6 entries, got " + loaded);

            Files.delete(folder.resolve("chunk_0.nbt"));
            Files.delete(folder.resolve("chunk_1.nbt"));
            if (persistence.readDataCompoundList(folder) != null) return fail("Only foreign files must not read as empty");
            return pass("Saves without a chunk count load");
        } catch (IOException e) {
            return fail("I/O error: " + e.getMessage());
        } finally {
            deleteTree(dir);
        }
    }

    // ========================================================================
    // Timer save/load regression tests (Issue #15)
    // ========================================================================

    /**
     * Issue #15 regression: a running timer must still be running after save/load.
     */
    private TestResult testTimerSaveLoadPreservesIsRunning() {
        TimerMillis timer = new TimerMillis(false);
        timer.start(10000);
        if (!timer.isRunning()) {
            return fail("Timer should be running after start()");
        }

        CompoundTag tag = new CompoundTag();
        timer.save(tag);

        TimerMillis loaded = new TimerMillis(false);
        loaded.load(tag);

        return assertTrue(
                "Issue #15: isRunning must be true after loading a running timer",
                loaded.isRunning());
    }

    /**
     * Issue #15 regression: a stopped timer must stay stopped after save/load.
     */
    private TestResult testTimerSaveLoadStoppedStaysStopped() {
        TimerMillis timer = new TimerMillis(false);
        // Do NOT start it — should remain stopped.

        CompoundTag tag = new CompoundTag();
        timer.save(tag);

        TimerMillis loaded = new TimerMillis(false);
        loaded.load(tag);

        return assertFalse(
                "Issue #15: isRunning must be false after loading a stopped timer",
                loaded.isRunning());
    }

    /**
     * Issue #15 regression: loading a tag from an older save format (no isRunning key)
     * should not crash, and should derive isRunning from startTime > 0.
     */
    private TestResult testTimerSaveLoadBackwardCompat() {
        // Simulate old save format: only startTime, duration, autoRestart (no isRunning key)
        CompoundTag oldFormatRunning = new CompoundTag();
        oldFormatRunning.putLong("startTime", System.currentTimeMillis());
        oldFormatRunning.putLong("duration", 5000L);
        oldFormatRunning.putBoolean("autoRestart", false);

        TimerMillis loadedRunning = new TimerMillis(false);
        boolean loadOk1 = loadedRunning.load(oldFormatRunning);
        if (!loadOk1) {
            return fail("load() should succeed for old format tag with valid keys");
        }
        if (!loadedRunning.isRunning()) {
            return fail("Issue #15 backward compat: isRunning should be true when startTime > 0 and no isRunning key");
        }

        CompoundTag oldFormatStopped = new CompoundTag();
        oldFormatStopped.putLong("startTime", 0L);
        oldFormatStopped.putLong("duration", 0L);
        oldFormatStopped.putBoolean("autoRestart", false);

        TimerMillis loadedStopped = new TimerMillis(false);
        boolean loadOk2 = loadedStopped.load(oldFormatStopped);
        if (!loadOk2) {
            return fail("load() should succeed for old format tag with startTime=0");
        }

        return assertFalse(
                "Issue #15 backward compat: isRunning should be false when startTime == 0 and no isRunning key",
                loadedStopped.isRunning());
    }
}
