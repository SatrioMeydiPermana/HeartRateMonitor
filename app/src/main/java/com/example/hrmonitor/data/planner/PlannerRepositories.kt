package com.example.hrmonitor.data.planner

import com.example.hrmonitor.data.model.DailyHrSummary
import com.example.hrmonitor.data.model.JournalEntry
import com.example.hrmonitor.data.model.JournalWrite
import com.example.hrmonitor.data.model.Todo
import com.example.hrmonitor.data.model.TodoDoneUpdate
import com.example.hrmonitor.data.model.TodoEdit
import com.example.hrmonitor.data.model.TodoInsert
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.ZoneId

class JournalRepository(private val supabase: SupabaseClient) {

    suspend fun list(from: LocalDate? = null, to: LocalDate? = null, limit: Long = 200): List<JournalEntry> =
        supabase.from("journal_entries").select {
            filter {
                if (from != null) gte("entry_date", from.toString())
                if (to != null) lte("entry_date", to.toString())
            }
            order("entry_date", Order.DESCENDING)
            order("id", Order.DESCENDING)
            limit(limit)
        }.decodeList<JournalEntry>()

    suspend fun add(entry: JournalWrite) {
        supabase.from("journal_entries").insert(entry)
    }

    suspend fun update(id: Long, entry: JournalWrite) {
        supabase.from("journal_entries").update(entry) { filter { eq("id", id) } }
    }

    suspend fun delete(id: Long) {
        supabase.from("journal_entries").delete { filter { eq("id", id) } }
    }
}

class TodoRepository(private val supabase: SupabaseClient) {

    suspend fun list(from: LocalDate? = null, to: LocalDate? = null, limit: Long = 500): List<Todo> =
        supabase.from("todos").select {
            filter {
                if (from != null) gte("for_date", from.toString())
                if (to != null) lte("for_date", to.toString())
            }
            order("for_date", Order.ASCENDING)
            order("id", Order.ASCENDING)
            limit(limit)
        }.decodeList<Todo>()

    suspend fun add(title: String, date: LocalDate) {
        supabase.from("todos").insert(TodoInsert(title, date.toString(), false))
    }

    suspend fun setDone(id: Long, done: Boolean) {
        supabase.from("todos").update(TodoDoneUpdate(done)) { filter { eq("id", id) } }
    }

    suspend fun edit(id: Long, title: String, date: LocalDate) {
        supabase.from("todos").update(TodoEdit(title, date.toString())) { filter { eq("id", id) } }
    }

    suspend fun delete(id: Long) {
        supabase.from("todos").delete { filter { eq("id", id) } }
    }
}

class RecapRepository(private val supabase: SupabaseClient) {

    suspend fun hrSummary(from: LocalDate, to: LocalDate): List<DailyHrSummary> =
        supabase.postgrest.rpc(
            "daily_hr_summary",
            buildJsonObject {
                put("p_from", from.toString())
                put("p_to", to.toString())
                put("p_tz", ZoneId.systemDefault().id)
            }
        ).decodeList<DailyHrSummary>()
}
