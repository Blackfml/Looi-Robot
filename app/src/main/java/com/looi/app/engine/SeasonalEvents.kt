package com.looi.app.engine

import com.looi.app.model.SeasonalTheme
import java.util.Calendar
import java.util.Locale

object SeasonalEvents {

    fun easterSunday(year: Int): Calendar {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return Calendar.getInstance().apply {
            set(year, month - 1, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    private fun sameDay(cal: Calendar, year: Int, month: Int, day: Int): Boolean =
        cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == month && cal.get(Calendar.DAY_OF_MONTH) == day

    fun themeFor(cal: Calendar = Calendar.getInstance(), birthdayMMdd: String = ""): SeasonalTheme {
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)

        val b = birthdayMMdd.trim()
        if (Regex("\\d{1,2}[-/]\\d{1,2}").matches(b)) {
            val parts = b.split("-", "/").mapNotNull { it.toIntOrNull() }
            if (parts.size == 2 && ((parts[0] == day && parts[1] == month) || (parts[0] == month && parts[1] == day))) return SeasonalTheme.ANIVERSARIO
        }

        if (month == 12 && day in 20..26) return SeasonalTheme.NATAL
        if ((month == 12 && day >= 28) || (month == 1 && day <= 3)) return SeasonalTheme.ANO_NOVO

        val easter = easterSunday(year)
        val carnaval = (easter.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -47) }
        val carnavalEnd = (carnaval.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 3) }
        if (cal.timeInMillis in carnaval.timeInMillis..carnavalEnd.timeInMillis) return SeasonalTheme.CARNAVAL

        val pascoaStart = (easter.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -2) }
        if (cal.timeInMillis in pascoaStart.timeInMillis..easter.timeInMillis) return SeasonalTheme.PASCOA

        if (month == 5) {
            val mothers = nthSunday(year, 5, 2)
            if (sameDay(cal, year, 5, mothers)) return SeasonalTheme.DIA_MAES
        }
        if (month == 8) {
            val fathers = nthSunday(year, 8, 2)
            if (sameDay(cal, year, 8, fathers)) return SeasonalTheme.DIA_PAIS
        }
        if (month == 6 && day in 12..24) return SeasonalTheme.FESTA_JUNINA

        if ((month == 1 && day <= 31) || month == 7 || (month == 12 && day >= 15) || (month == 2 && day <= 15)) {
            return SeasonalTheme.FERIAS
        }
        return SeasonalTheme.NONE
    }

    fun nthSunday(year: Int, month: Int, n: Int): Int {
        val c = Calendar.getInstance().apply { set(year, month - 1, 1, 12, 0, 0) }
        val firstSunday = 1 + ((7 - c.get(Calendar.DAY_OF_WEEK) + 1) % 7)
        return firstSunday + (n - 1) * 7
    }

    fun label(theme: SeasonalTheme): String = when (theme) {
        SeasonalTheme.NATAL -> "Natal"
        SeasonalTheme.ANO_NOVO -> "Ano Novo"
        SeasonalTheme.CARNAVAL -> "Carnaval"
        SeasonalTheme.PASCOA -> "Páscoa"
        SeasonalTheme.DIA_MAES -> "Dia das Mães"
        SeasonalTheme.DIA_PAIS -> "Dia dos Pais"
        SeasonalTheme.FESTA_JUNINA -> "Festa Junina"
        SeasonalTheme.ANIVERSARIO -> "Aniversário"
        SeasonalTheme.FERIAS -> "Férias"
        SeasonalTheme.NONE -> ""
    }

    fun greeting(theme: SeasonalTheme, userName: String): String? {
        val name = userName.trim().ifBlank { "amiga" }
        return when (theme) {
            SeasonalTheme.NATAL -> "Feliz Natal, $name! Que tal um chocolate quentinho e muitos abraços?"
            SeasonalTheme.ANO_NOVO -> "Feliz Ano Novo, $name! Que esse ano venha cheio de risadas e memórias novas!"
            SeasonalTheme.CARNAVAL -> "Oi, $name! É Carnaval! Bora pular com confete e purpurina... eu só olho, tá?"
            SeasonalTheme.PASCOA -> "Feliz Páscoa, $name! O coelhinho passou por aqui e deixou brilhos no ar!"
            SeasonalTheme.DIA_MAES -> "Feliz Dia das Mães! Manda um beijo carinhoso para quem cuida de você, $name."
            SeasonalTheme.DIA_PAIS -> "Feliz Dia dos Pais! Um abraço forte para os pais incríveis, $name."
            SeasonalTheme.FESTA_JUNINA -> "Olha o São João, $name! Quero ouvir o forró e sonhar com canjica!"
            SeasonalTheme.ANIVERSARIO -> "Feliz aniversário, $name! Parabéns! Que orgulho poder comemorar com você!"
            SeasonalTheme.FERIAS -> "Dias de férias, $name! Bora aproveitar cada pedacinho sem pressa!"
            SeasonalTheme.NONE -> null
        }
    }
}
