package com.example.hrmonitor.ui.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hrmonitor.data.model.FriendRow
import com.example.hrmonitor.data.model.SearchUser
import com.example.hrmonitor.ui.components.*
import com.example.hrmonitor.ui.theme.Orange
import com.example.hrmonitor.ui.theme.TextSecondary

@Composable
fun FriendsScreen(vm: FriendsViewModel, onOpenChat: (FriendRow) -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenTitle("Teman", "Cari lewat username, lalu ngobrol")
        Box(Modifier.padding(horizontal = 20.dp)) {
            GlassField(ui.query, vm::onQuery, "Cari username (min. 3 huruf)", prefix = "@")
        }
        ErrorText(ui.error?.let { it })
        ui.info?.let { Text(it, color = Orange, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (ui.query.length >= 3) {
                item { SectionLabel(if (ui.searching) "Mencari…" else "Hasil pencarian") }
                if (!ui.searching && ui.results.isEmpty()) {
                    item { Text("Tidak ada user dengan username itu.", fontSize = 13.sp, color = TextSecondary, modifier = Modifier.padding(horizontal = 24.dp)) }
                }
                items(ui.results, key = { "s" + it.id }) { u ->
                    val rel = ui.rows.firstOrNull { it.userId == u.id }
                    SearchRow(u, rel, onAdd = { vm.sendRequest(u) }, onAccept = { rel?.let { vm.respond(it, true) } })
                }
            }

            if (ui.incoming.isNotEmpty()) {
                item { SectionLabel("Permintaan masuk") }
                items(ui.incoming, key = { "i" + it.friendshipId }) { r ->
                    PersonRow(r.fullName, r.username, r.avatarUrl) {
                        SmallPill("Tolak", { vm.respond(r, false) })
                        Spacer(Modifier.width(6.dp))
                        SmallPill("Terima", { vm.respond(r, true) }, accent = true)
                    }
                }
            }
            if (ui.outgoing.isNotEmpty()) {
                item { SectionLabel("Menunggu persetujuan") }
                items(ui.outgoing, key = { "o" + it.friendshipId }) { r ->
                    PersonRow(r.fullName, r.username, r.avatarUrl) { SmallPill("Batalkan", { vm.remove(r) }) }
                }
            }

            item { SectionLabel("Teman (${ui.friends.size})") }
            when {
                ui.loading -> item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator(color = Orange) } }
                ui.friends.isEmpty() -> item { EmptyState("", "Belum ada teman", "Cari username temanmu di kolom atas, kirim permintaan, dan mulai chat setelah disetujui.") }
                else -> items(ui.friends, key = { "f" + it.friendshipId }) { r -> FriendRowItem(r) { onOpenChat(r) } }
            }
        }
    }
}

@Composable
private fun PersonRow(name: String, username: String, avatar: String?, trailing: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(avatar, name, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("@$username", fontSize = 12.sp, color = TextSecondary, maxLines = 1)
        }
        trailing()
    }
}

@Composable
private fun SearchRow(u: SearchUser, rel: FriendRow?, onAdd: () -> Unit, onAccept: () -> Unit) {
    PersonRow(u.fullName, u.username, u.avatarUrl) {
        when {
            rel == null -> SmallPill("Tambah", onAdd, accent = true)
            rel.status == "accepted" -> SmallPill("Teman", {}, enabled = false)
            rel.incoming -> SmallPill("Terima", onAccept, accent = true)
            else -> SmallPill("Menunggu", {}, enabled = false)
        }
    }
}

@Composable
private fun FriendRowItem(r: FriendRow, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(r.avatarUrl, r.fullName, 50.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(r.fullName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                r.lastMessage ?: "@${r.username}",
                fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (r.unread > 0) Color.White else TextSecondary,
                fontWeight = if (r.unread > 0) FontWeight.SemiBold else FontWeight.Normal
            )
        }
        if (r.unread > 0) {
            Box(Modifier.defaultMinSize(minWidth = 22.dp, minHeight = 22.dp).background(Orange, CircleShape).padding(horizontal = 6.dp), Alignment.Center) {
                Text(if (r.unread > 99) "99+" else r.unread.toString(), color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
