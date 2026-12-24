package id.dosa.app.data.local

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DosaDatabaseMigrationTest {

    @Test
    fun migration1To2Sql_matchesExportedRoomSchemaV2AndKeepsV1Intact() {
        val schemasDir = resolveSchemasDir()
        val v1File = File(schemasDir, "1.json")
        val v2File = File(schemasDir, "2.json")

        assertTrue("Skema 1.json harus tetap ada", v1File.exists())
        assertTrue("Skema 2.json harus diekspor oleh Room KSP", v2File.exists())

        val v1Json = v1File.readText()
        assertTrue(v1Json.contains("\"version\": 1"))

        val v2Json = v2File.readText()
        assertTrue(v2Json.contains("\"version\": 2"))
        assertTrue(v2Json.contains("\"tableName\": \"scheduled_transfers\""))

        val expectedStatements = extractScheduledTransfersCreateSqls(v2Json)
        assertEquals(4, expectedStatements.size)

        val actualStatements = DosaDatabase.MIGRATION_1_2_STATEMENTS.map(::normalizeSql)
        assertEquals(expectedStatements.map(::normalizeSql), actualStatements)
    }

    private fun resolveSchemasDir(): File {
        val candidates = listOf(
            File("schemas/id.dosa.app.data.local.DosaDatabase"),
            File("app/schemas/id.dosa.app.data.local.DosaDatabase"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Direktori schemas Room tidak ditemukan dari working directory: ${File(".").absolutePath}")
    }

    private fun extractScheduledTransfersCreateSqls(v2Json: String): List<String> {
        val startIdx = v2Json.indexOf("\"tableName\": \"scheduled_transfers\"")
        require(startIdx >= 0) { "Entitas scheduled_transfers tidak ditemukan di 2.json" }
        val section = v2Json.substring(startIdx)
        val regex = Regex("\"createSql\":\\s*\"([^\"]+)\"")
        return regex.findAll(section)
            .map { match ->
                match.groupValues[1]
                    .replace("\${TABLE_NAME}", "scheduled_transfers")
                    .replace("\\\"", "\"")
            }
            .toList()
    }

    private fun normalizeSql(sql: String): String =
        sql.trim()
            .replace(Regex("\\s+"), " ")
            .replace(" ,", ",")
            .replace("( ", "(")
            .replace(" )", ")")
}
