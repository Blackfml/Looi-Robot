package com.looi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looi.app.model.AgendaItem
import com.looi.app.model.FactCategory
import com.looi.app.model.MemoryFact
import com.looi.app.viewmodel.ChatMessage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun categoryColor(category: String): Color = when (category) {
    FactCategory.MUSICA -> LooiColors.Cyan
    FactCategory.COMIDA -> LooiColors.Amber
    FactCategory.GOSTO -> LooiColors.Pink
    FactCategory.DESGOSTO -> LooiColors.Orange
    FactCategory.PESSOA -> Color(0xFFB58CFF)
    FactCategory.ROTINA -> Color(0xFF7CE0A3)
    FactCategory.TRABALHO -> Color(0xFF7FB8FF)
    FactCategory.ANIVERSARIO -> LooiColors.Amber
    else -> LooiColors.TextSecondary
}

@Composable
fun MemoriesScreen(
    facts: List<MemoryFact>,
    conversation: List<ChatMessage>,
    userName: String,
    onAddFact: (String) -> Unit,
    onRemoveFact: (Long) -> Unit,
    onClearConversation: () -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by rememberSaveable { mutableStateOf(0) }
    val validMessages = remember(conversation) { conversation.filter { it.text.isNotBlank() } }
    val accent = LooiColors.Cyan
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(accent.copy(alpha = 0.13f))
                    .border(1.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(23.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Memórias",
                        color = LooiColors.TextPrimary,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = facts.size.toString(),
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(accent.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = if (userName.isBlank()) "O que o LOOI aprendeu sobre você"
                    else "O que o LOOI aprendeu sobre $userName",
                    color = LooiColors.TextMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(LooiColors.Surface1)
                .border(1.dp, LooiColors.Stroke, RoundedCornerShape(16.dp))
                .padding(4.dp)
        ) {
            SubTabPill(
                label = "Fatos (${facts.size})",
                selected = subTab == 0,
                accent = accent,
                onClick = { subTab = 0 },
                modifier = Modifier.weight(1f)
            )
            SubTabPill(
                label = "Conversas (${validMessages.size})",
                selected = subTab == 1,
                accent = accent,
                onClick = { subTab = 1 },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(12.dp))
        if (subTab == 0) {
            FactsTab(
                facts = facts,
                onAddFact = onAddFact,
                onRemoveFact = onRemoveFact,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else {
            ConversationTab(
                messages = validMessages,
                onClearConversation = onClearConversation,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}

@Composable
private fun SubTabPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
            .border(1.dp, if (selected) accent.copy(alpha = 0.5f) else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) LooiColors.TextPrimary else LooiColors.TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun FactsTab(
    facts: List<MemoryFact>,
    onAddFact: (String) -> Unit,
    onRemoveFact: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var input by rememberSaveable { mutableStateOf("") }
    fun submit() {
        val clean = input.trim()
        if (clean.isNotEmpty()) {
            onAddFact(clean)
            input = ""
        }
    }
    val sortedFacts = remember(facts) { facts.sortedByDescending { it.createdAt } }
    Column(modifier = modifier) {
        val accent = LooiColors.Cyan
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        text = "Ensinar algo (opcional)...",
                        color = LooiColors.TextMuted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                textStyle = TextStyle(color = LooiColors.TextPrimary, fontSize = 14.sp),
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = LooiColors.TextPrimary,
                    unfocusedTextColor = LooiColors.TextPrimary,
                    cursorColor = accent,
                    focusedContainerColor = LooiColors.Surface1,
                    unfocusedContainerColor = LooiColors.Surface1,
                    focusedBorderColor = accent.copy(alpha = 0.75f),
                    unfocusedBorderColor = LooiColors.Stroke,
                    focusedPlaceholderColor = LooiColors.TextMuted,
                    unfocusedPlaceholderColor = LooiColors.TextMuted
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() })
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        if (input.isNotBlank()) {
                            Brush.linearGradient(listOf(Color(0xFF6FF4FF), Color(0xFF3FA9FF)))
                        } else {
                            SolidColor(LooiColors.Surface2)
                        }
                    )
                    .clickable(enabled = input.isNotBlank()) { submit() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Adicionar fato",
                    tint = if (input.isNotBlank()) LooiColors.Ink else LooiColors.TextMuted,
                    modifier = Modifier.size(23.dp)
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = "O LOOI aprende sozinho durante as conversas: gostos, músicas, comidas, pessoas e rotina.",
            color = LooiColors.TextMuted,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(Modifier.height(10.dp))
        if (facts.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Psychology,
                accent = LooiColors.Cyan,
                title = "O cérebro está vazio",
                text = "Converse com o LOOI. Quando você contar um gosto, uma música favorita ou o nome do seu bicho, ele guarda aqui sozinho.",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(sortedFacts, key = { it.id }) { fact ->
                    FactCard(fact = fact, onRemove = { onRemoveFact(fact.id) })
                }
            }
        }
    }
}

@Composable
private fun FactCard(
    fact: MemoryFact,
    onRemove: () -> Unit
) {
    val accent = categoryColor(fact.category)
    val shape = RoundedCornerShape(17.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LooiColors.Surface1)
            .border(1.dp, LooiColors.Stroke, shape)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = FactCategory.label(fact.category).uppercase(Locale("pt", "BR")),
                    color = accent,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.13f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
                if (fact.source == "manual") {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "manual",
                        color = LooiColors.TextMuted,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                } else if (fact.source == "ai") {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "IA",
                        color = LooiColors.TextMuted,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = fact.text,
                color = LooiColors.TextPrimary,
                fontSize = 14.sp,
                lineHeight = 19.sp
            )
        }
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Esquecer fato",
                tint = LooiColors.TextMuted,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun ConversationTab(
    messages: List<ChatMessage>,
    onClearConversation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val recent = remember(messages) { messages.takeLast(80).reversed() }
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Últimas conversas salvas (${messages.size}, máx. 400)",
                color = LooiColors.TextMuted,
                fontSize = 11.5.sp,
                modifier = Modifier.weight(1f)
            )
            if (messages.isNotEmpty()) {
                Text(
                    text = "Limpar",
                    color = LooiColors.Orange,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(LooiColors.Orange.copy(alpha = 0.12f))
                        .clickable(onClick = onClearConversation)
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        if (messages.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.ChatBubbleOutline,
                accent = LooiColors.Cyan,
                title = "Nenhuma conversa ainda",
                text = "Puxe papo com o LOOI e cada mensagem fica guardada aqui para ele lembrar do contexto.",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(recent, key = { it.id }) { message ->
                    ConversationCard(message = message)
                }
            }
        }
    }
}

@Composable
private fun ConversationCard(message: ChatMessage) {
    val user = message.fromUser
    val accent = if (user) LooiColors.Cyan else LooiColors.Pink
    val shape = RoundedCornerShape(17.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LooiColors.Surface1)
            .border(1.dp, LooiColors.Stroke, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (user) "Você" else "LOOI",
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.weight(1f))
            if (message.ts > 0L) {
                val stamp = rememberStamp(message.ts)
                Text(
                    text = stamp,
                    color = LooiColors.TextMuted,
                    fontSize = 10.sp
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = message.text,
            color = LooiColors.TextPrimary,
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            maxLines = 6,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun rememberStamp(ts: Long): String {
    val format = remember { SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR")) }
    return remember(ts) { format.format(Date(ts)) }
}

@Composable
fun AgendaScreen(
    items: List<AgendaItem>,
    onAdd: (String) -> Unit,
    onRemove: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val texts = remember(items) { items.map { it.text } }
    val ids = remember(items) { items.map { it.id } }
    ListScreenScaffold(
        title = "Agenda",
        subtitle = "Compromissos anotados pelo LOOI",
        icon = Icons.Rounded.Event,
        accent = LooiColors.Amber,
        placeholder = "Ex.: Dentista amanhã às 15h",
        items = texts,
        itemKeys = ids,
        emptyTitle = "Agenda vazia",
        emptyText = "Anote um compromisso e o LOOI vai te lembrar na hora certa.",
        onAdd = onAdd,
        onRemove = { index -> ids.getOrNull(index)?.let(onRemove) },
        modifier = modifier
    )
}

@Composable
private fun ListScreenScaffold(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    placeholder: String,
    items: List<String>,
    emptyTitle: String,
    emptyText: String,
    onAdd: (String) -> Unit,
    onRemove: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemKeys: List<Long> = emptyList()
) {
    var input by rememberSaveable { mutableStateOf("") }
    fun submit() {
        val clean = input.trim()
        if (clean.isNotEmpty()) {
            onAdd(clean)
            input = ""
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(accent.copy(alpha = 0.13f))
                    .border(1.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(23.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        color = LooiColors.TextPrimary,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = items.size.toString(),
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(accent.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = subtitle,
                    color = LooiColors.TextMuted,
                    fontSize = 12.sp
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        text = placeholder,
                        color = LooiColors.TextMuted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                textStyle = TextStyle(color = LooiColors.TextPrimary, fontSize = 14.sp),
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = LooiColors.TextPrimary,
                    unfocusedTextColor = LooiColors.TextPrimary,
                    cursorColor = accent,
                    focusedContainerColor = LooiColors.Surface1,
                    unfocusedContainerColor = LooiColors.Surface1,
                    focusedBorderColor = accent.copy(alpha = 0.75f),
                    unfocusedBorderColor = LooiColors.Stroke,
                    focusedPlaceholderColor = LooiColors.TextMuted,
                    unfocusedPlaceholderColor = LooiColors.TextMuted
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() })
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (input.isNotBlank()) {
                            Brush.linearGradient(listOf(Color(0xFF6FF4FF), Color(0xFF3FA9FF)))
                        } else {
                            SolidColor(LooiColors.Surface2)
                        }
                    )
                    .clickable(enabled = input.isNotBlank()) { submit() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Adicionar",
                    tint = if (input.isNotBlank()) LooiColors.Ink else LooiColors.TextMuted,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        if (items.isEmpty()) {
            EmptyState(
                icon = icon,
                accent = accent,
                title = emptyTitle,
                text = emptyText,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                itemsIndexed(
                    items = items,
                    key = { index, _ -> itemKeys.getOrNull(index) ?: index }
                ) { index, item ->
                    ListItemCard(
                        index = index,
                        text = item,
                        accent = accent,
                        onRemove = { onRemove(index) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ListItemCard(
    index: Int,
    text: String,
    accent: Color,
    onRemove: () -> Unit
) {
    val shape = RoundedCornerShape(17.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LooiColors.Surface1)
            .border(1.dp, LooiColors.Stroke, shape)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = (index + 1).toString().padStart(2, '0'),
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(Modifier.width(11.dp))
        Text(
            text = text,
            color = LooiColors.TextPrimary,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Remover",
                tint = LooiColors.TextMuted,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun EmptyState(
    icon: ImageVector,
    accent: Color,
    title: String,
    text: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(78.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.09f))
                .border(1.dp, accent.copy(alpha = 0.24f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            color = LooiColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = text,
            color = LooiColors.TextMuted,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
    }
}
