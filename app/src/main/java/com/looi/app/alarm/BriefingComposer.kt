package com.looi.app.alarm

import android.content.Context
import com.looi.app.data.LooiDb
import com.looi.app.data.SettingsStore
import com.looi.app.engine.NewsRepository
import com.looi.app.engine.NewsScope
import com.looi.app.engine.SeasonalEvents
import com.looi.app.engine.WeatherService
import java.util.Calendar

object BriefingComposer {
    suspend fun compose(context: Context): String {
        val app = context.applicationContext
        val settings = SettingsStore(app).load()
        val parts = ArrayList<String>()
        val name = settings.userName.trim()
        parts.add(if (name.isBlank()) "Bom dia!" else "Bom dia, $name!")
        runCatching {
            val theme = SeasonalEvents.themeFor(Calendar.getInstance(), settings.birthday)
            SeasonalEvents.greeting(theme, name)?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        }
        val city = settings.city.trim()
        if (city.isNotBlank()) {
            runCatching { WeatherService(app).get(city) }
                .onSuccess { parts.add(it.detailedSpoken()) }
                .onFailure { parts.add("Não consegui consultar o clima agora.") }
        }
        val news = NewsRepository(app)
        runCatching {
            val br = news.headlines(NewsScope.BRASIL, lightOnly = settings.lightNews).take(2)
            if (br.isNotEmpty()) parts.add("Nas notícias do Brasil: " + br.joinToString("; ") { it.title } + ".")
        }
        if (city.isNotBlank()) {
            runCatching {
                val local = news.headlines(NewsScope.CIDADE, city = city, lightOnly = settings.lightNews).take(1)
                if (local.isNotEmpty()) parts.add("Notícias de $city: " + local.joinToString("; ") { it.title } + ".")
            }
        }
        val db = LooiDb(app)
        try {
            val rems = db.loadReminders().filter { !it.completed }.sortedBy { it.triggerAtMillis }.take(4)
            if (rems.isNotEmpty()) {
                parts.add("Seus lembretes: " + rems.joinToString("; ") { "${it.title} em ${ReminderParser.formatDate(it.triggerAtMillis)}" } + ".")
            } else {
                parts.add("Você não tem lembretes pendentes.")
            }
        } finally {
            db.close()
        }
        parts.add("Beba uma aguinha e comece o dia com calma. Eu tô aqui com você!")
        return parts.joinToString(" ")
    }
}
