
package com.kyu.campusgrade.server;

import com.kyu.campusgrade.model.MarkRecord;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

class MarkStoreTest {

    private MarkStore markStore;

    @BeforeEach
    void setUp() {
        markStore = new MarkStore();
    }

    @Test
    void shouldSaveMarkSuccessfully() {

        MarkRecord record = markStore.saveMark(
                "KYU001",
                "SPC2401",
                78
        );

        assertNotNull(record);
        assertEquals(78, record.getMark());
        assertEquals("KYU001", record.getStudentId());
        assertEquals("SPC2401", record.getUnitCode());
    }

    @Test
    void shouldRetrieveExistingMark() {

        markStore.saveMark("KYU001", "SPC2401", 78);

        Optional<MarkRecord> result =
                markStore.findMark("KYU001", "SPC2401");

        assertTrue(result.isPresent());
        assertEquals(78, result.get().getMark());
    }

    @Test
    void shouldUpdateExistingMark() {

        markStore.saveMark("KYU001", "SPC2401", 78);
        markStore.saveMark("KYU001", "SPC2401", 85);

        Optional<MarkRecord> result =
                markStore.findMark("KYU001", "SPC2401");

        assertTrue(result.isPresent());
        assertEquals(85, result.get().getMark());
    }

    @Test
    void shouldRejectMarkAbove100() {

        assertThrows(
                IllegalArgumentException.class,
                () -> markStore.saveMark(
                        "KYU001",
                        "SPC2401",
                        150
                )
        );
    }

    @Test
    void shouldRejectNegativeMark() {

        assertThrows(
                IllegalArgumentException.class,
                () -> markStore.saveMark(
                        "KYU001",
                        "SPC2401",
                        -5
                )
        );
    }

    @Test
    void shouldRejectEmptyStudentId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> markStore.saveMark(
                        "",
                        "SPC2401",
                        78
                )
        );
    }

    @Test
    void shouldHandleUnknownStudent() {

        Optional<MarkRecord> result =
                markStore.findMark("UNKNOWN001", "SPC2401");

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldHandleMissingUnitMark() {

        markStore.saveMark("KYU001", "SPC2401", 78);

        Optional<MarkRecord> result =
                markStore.findMark("KYU001", "SPC2402");

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldCountStudentsCorrectly() {

        markStore.saveMark("KYU001", "SPC2401", 78);
        markStore.saveMark("KYU002", "SPC2401", 85);
        markStore.saveMark("KYU003", "SPC2401", 90);

        assertEquals(3, markStore.getStudentCount());
    }

    @Test
    void shouldHandle20ConcurrentSubmissions() throws Exception {

        int numberOfClients = 20;

        ExecutorService executor =
                Executors.newFixedThreadPool(numberOfClients);

        try {
            List<Callable<MarkRecord>> tasks = new ArrayList<>();

            for (int i = 1; i <= numberOfClients; i++) {

                final int clientNumber = i;

                tasks.add(() -> markStore.saveMark(
                        "KYU001",
                        "UNIT" + clientNumber,
                        50 + clientNumber
                ));
            }

            List<Future<MarkRecord>> results =
                    executor.invokeAll(tasks);

            for (Future<MarkRecord> result : results) {
                assertNotNull(result.get());
            }

            assertEquals(
                    numberOfClients,
                    markStore.getMarkCount("KYU001")
            );

        } finally {
            executor.shutdownNow();
        }
    }
}
