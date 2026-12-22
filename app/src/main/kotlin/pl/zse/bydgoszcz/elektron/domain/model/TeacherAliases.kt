package pl.zse.bydgoszcz.elektron.domain.model

/** Nazwy wyłącznie do wyświetlania. W bazie, przy dopasowaniu grup i przy udostępnianiu zostają dane szkoły. */
data class TeacherAliases(val names: Map<String, String> = emptyMap()) {
    fun teacher(group: LessonGroup): String? {
        val original = group.teacherFullName?.takeIf { it.isNotBlank() } ?: group.teacherCode
        if (names.isEmpty()) return original
        return key(group)?.let(names::get) ?: original
    }

    private fun alias(raw: String): String? {
        val name = TeacherNames.display(raw).replace(whitespace, " ")
        names[name]?.let { return it }
        // Plan podaje inicjał, zastępstwa często pełne imię. Nie zgadujemy po samym nazwisku.
        val first = name.substringBefore(' ')
        if (first.length < 2 || first == name || !first.all(Char::isLetter)) return null
        return names["${first.first()}. ${name.substringAfter(' ')}"]
    }

    fun substitution(sub: Substitution): Substitution {
        if (names.isEmpty()) return sub
        val original = alias(sub.originalTeacher)
        val replacement = sub.substituteTeacher?.let(::alias)
        if (original == null && replacement == null) return sub
        return sub.copy(originalTeacher = original ?: sub.originalTeacher,
            substituteTeacher = replacement ?: sub.substituteTeacher)
    }

    fun lessons(plan: List<Lesson>): List<Lesson> = if (names.isEmpty()) plan else plan.map(::lesson)

    /** Kopia dopiero po doborze lekcji i grup, dla widżetów i powiadomień. */
    fun lesson(lesson: Lesson): Lesson {
        if (names.isEmpty()) return lesson
        return lesson.copy(
            groups = lesson.groups.map { group ->
                key(group)?.let(names::get)?.let { group.copy(teacherFullName = it) } ?: group
            },
            substitution = lesson.substitution?.let(::substitution),
            substitutions = lesson.substitutions.map(::substitution)
        )
    }

    companion object {
        private val whitespace = Regex("\\s+")

        fun key(group: LessonGroup): String? =
            (group.teacherFullName?.takeIf { it.isNotBlank() } ?: group.teacherCode)
                ?.let(::schoolName)

        fun schoolName(raw: String): String? =
            TeacherNames.display(raw).replace(whitespace, " ").takeUnless { it.isBlank() || it.equals("wakat", true) }

        fun teachers(lessons: List<Lesson>, groups: Map<String, String>): List<String> =
            LessonGroups.filter(lessons, groups).asSequence().flatMap { it.groups.asSequence() }
                .mapNotNull(::key).distinct().sortedWith(compareBy({ it.substringAfter(' ').lowercase() }, { it })).toList()
    }
}
