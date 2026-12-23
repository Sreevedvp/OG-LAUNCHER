package app.oglauncher.core.domain

/** Reads the case files in `src/test/resources/cases`. */
object Cases {
    fun lines(file: String): List<String> =
        checkNotNull(javaClass.getResource("/cases/$file")) { "no case file $file" }.readText().lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }

    fun rows(file: String): List<List<String>> = lines(file).map { it.split('|') }

    /** Runs every row and reports all failures together, by name. */
    fun check(file: String, columns: Int, test: (List<String>) -> Unit) {
        val rows = rows(file)
        check(rows.isNotEmpty()) { "$file has no cases" }
        val failures = rows.mapNotNull { row ->
            runCatching {
                check(row.size == columns) { "has ${row.size} fields, expected $columns" }
                test(row)
            }.exceptionOrNull()?.let { "${row[0]}: ${it.message}" }
        }
        if (failures.isNotEmpty()) throw AssertionError("${failures.size} of ${rows.size} cases failed in $file\n" + failures.joinToString("\n"))
    }

    fun String.items(): List<String> = split(',').filter { it.isNotBlank() }
}
