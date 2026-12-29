package com.russoviller.cryogenic.game.control.zl

import org.junit.Assert.assertEquals
import org.junit.Test

class ZlControlStoreTest {
    @Test fun profileStoreRoundTripsTheWholeLayout() {
        val directory = java.nio.file.Files.createTempDirectory("zl-controls-test").toFile()
        try {
            val file = java.io.File(directory, "survival.json")
            val layout = ZlControlLayout.survival()
            ZlControlStore.save(file, layout)
            assertEquals(layout, ZlControlStore.loadOrCreate(file))
        } finally {
            directory.deleteRecursively()
        }
    }
}
