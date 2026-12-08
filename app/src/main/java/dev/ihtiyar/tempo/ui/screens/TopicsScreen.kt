package dev.ihtiyar.tempo.ui.screens

import dev.ihtiyar.tempo.ui.components.SectionLabel
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.data.db.Category
import dev.ihtiyar.tempo.data.db.Topic
import dev.ihtiyar.tempo.ui.AppActions
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ButtonKind
import dev.ihtiyar.tempo.ui.components.ChipFlow
import dev.ihtiyar.tempo.ui.components.ConfirmDialog
import dev.ihtiyar.tempo.ui.components.Divider
import dev.ihtiyar.tempo.ui.components.IconBox
import dev.ihtiyar.tempo.ui.components.Pill
import dev.ihtiyar.tempo.ui.components.Pressable
import dev.ihtiyar.tempo.ui.components.ProgressBar
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.components.TempoCard
import dev.ihtiyar.tempo.ui.components.TempoCheckbox
import dev.ihtiyar.tempo.ui.components.TempoSheet
import dev.ihtiyar.tempo.ui.components.TempoTextField
import dev.ihtiyar.tempo.ui.subjectColor
import dev.ihtiyar.tempo.ui.subjectLabel
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType

private sealed interface TopicsEdit {
    data class TopicE(val topic: Topic?, val subject: String, val categoryId: String) : TopicsEdit
    data class CategoryE(val category: Category?, val subject: String) : TopicsEdit
    data class SubjectE(val id: String?) : TopicsEdit
}

@Composable
fun TopicsScreen(state: AppState, actions: AppActions, onManageSubjects: () -> Unit) {
    val c = Tempo.colors
    val schedule = state.schedule
    val subjects = schedule.topicSubjects
    var subjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var categoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<TopicsEdit?>(null) }

    // Large screens: subject, summary and categories on the left, the topic list on the right.
    TwoPane(gap = 12.dp, leftWeight = 1f, rightWeight = 1.25f, left = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.tab_topics), Modifier.weight(1f), style = TempoType.display, color = c.text)
            IconBox(TempoIcons.Settings, stringResource(R.string.manage_subjects), onManageSubjects)
        }
        if (subjects.isEmpty()) {
            EmptyCard(stringResource(R.string.no_subjects_title), stringResource(R.string.no_subjects_text), stringResource(R.string.add_subject)) {
                editing = TopicsEdit.SubjectE(null)
            }
            return@TwoPane
        }
        val subject = subjectId?.takeIf { it in subjects } ?: subjects.first()
        val color = subjectColor(subject)
        val categories = schedule.categoriesOf(subject)
        val category = categories.firstOrNull { it.id == categoryId } ?: categories.firstOrNull()

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            subjects.forEach { s -> Pill(subjectLabel(s), s == subject, { subjectId = s; categoryId = null }, selectedColor = subjectColor(s)) }
            Pill("+ " + stringResource(R.string.subject), false, { editing = TopicsEdit.SubjectE(null) })
        }

        // Subject summary + edit
        val all = schedule.allTopics(subject)
        val allDone = all.count { state.checks[it.id]?.done == true }
        TempoCard(Modifier.fillMaxWidth(), radius = 16.dp, padding = PaddingValues(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(subjectLabel(subject), style = TempoType.heading, color = c.text)
                    Text(stringResource(R.string.topics_done_of, allDone, all.size), style = TempoType.caption, color = c.text2)
                    ProgressBar(if (all.isEmpty()) 0f else allDone / all.size.toFloat(), color, c.track, Modifier.fillMaxWidth())
                }
                IconBox(TempoIcons.Edit, stringResource(R.string.edit_subject), { editing = TopicsEdit.SubjectE(subject) }, filled = false)
            }
        }
        schedule.subjects[subject]?.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = TempoType.caption, color = c.text2) }

        if (isWide) {
            // Large screens: every sub-category with its own progress; the selected one opens on the right.
            SectionLabel(stringResource(R.string.categories_label))
            TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                categories.forEachIndexed { i, g ->
                    if (i > 0) Divider()
                    val items = schedule.topicsIn(g.id)
                    val n = items.count { state.checks[it.id]?.done == true }
                    val sel = g == category
                    Pressable(
                        { categoryId = g.id }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(0.dp),
                        color = if (sel) c.accentSoft else Color.Transparent, pressScale = 1f, role = Role.Tab,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.width(4.dp).height(30.dp).background(if (sel) color else Color.Transparent, CircleShape))
                            Column(Modifier.weight(1f)) {
                                Text(g.title.ifBlank { stringResource(R.string.general) }, style = TempoType.bodyStrong, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = buildString {
                                    g.questions?.let { append(stringResource(R.string.questions_n, it)).append(" · ") }
                                    append(stringResource(R.string.topics_done_of, n, items.size))
                                }
                                Text(sub, style = TempoType.caption, color = c.text2)
                            }
                            ProgressBar(if (items.isEmpty()) 0f else n / items.size.toFloat(), color, c.track, Modifier.width(90.dp))
                        }
                    }
                }
            }
            TempoButton(
                "+ " + stringResource(R.string.category), { editing = TopicsEdit.CategoryE(null, subject) },
                Modifier.fillMaxWidth(), kind = ButtonKind.Outline, height = 44.dp,
            )
        } else {
            // Category tabs
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (categories.size > 1 || categories.any { it.title.isNotBlank() }) {
                    categories.forEach { g ->
                        val sel = g == category
                        val fg by animateColorAsState(if (sel) c.text else c.text2, label = "seg")
                        val lineW by animateDpAsState(if (sel) 32.dp else 0.dp, tween(220), label = "line")
                        Pressable(onClick = { categoryId = g.id }, shape = RoundedCornerShape(8.dp), pressScale = 0.95f, role = Role.Tab) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    g.title.ifBlank { stringResource(R.string.general) },
                                    Modifier.padding(horizontal = 2.dp, vertical = 10.dp),
                                    style = TempoType.label.copy(fontSize = TempoType.caption.fontSize * 1.08), color = fg, maxLines = 1,
                                )
                                Box(Modifier.height(2.dp).width(lineW).background(color, CircleShape))
                            }
                        }
                    }
                }
                Pressable({ editing = TopicsEdit.CategoryE(null, subject) }, shape = CircleShape, color = c.lineSoft, pressScale = 0.92f) {
                    Text("+ " + stringResource(R.string.category), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = TempoType.caption, color = c.text2, maxLines = 1)
                }
            }
        }

    }, right = {
        if (subjects.isEmpty()) return@TwoPane
        val subject = subjectId?.takeIf { it in subjects } ?: subjects.first()
        val color = subjectColor(subject)
        val categories = schedule.categoriesOf(subject)
        val category = categories.firstOrNull { it.id == categoryId } ?: categories.firstOrNull()
        if (isWide) Spacer(Modifier.height(4.dp))
        if (category == null) {
            // No categories: topics live in one plain list (nothing forced like "Genel").
            val loose = schedule.allTopics(subject)
            if (loose.isNotEmpty()) {
                TempoCard(Modifier.fillMaxWidth().animateContentSize(), padding = PaddingValues(0.dp)) {
                    loose.forEachIndexed { i, item ->
                        if (i > 0) Divider()
                        TopicRow(item, state, actions, color) { editing = TopicsEdit.TopicE(item, subject, "") }
                    }
                }
            } else {
                Text(stringResource(R.string.no_topics_yet), style = TempoType.body, color = c.text2)
            }
            TempoButton(
                stringResource(R.string.add_topic), { editing = TopicsEdit.TopicE(null, subject, "") },
                Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = TempoIcons.Plus, height = 48.dp,
            )
            return@TwoPane
        }

        AnimatedContent(category.id, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "cat") { cid ->
            val cat = categories.firstOrNull { it.id == cid } ?: category
            val items = schedule.topicsIn(cat.id)
            val done = items.count { state.checks[it.id]?.done == true }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TempoCard(Modifier.fillMaxWidth(), radius = 16.dp, padding = PaddingValues(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            val header = buildString {
                                append(cat.title.ifBlank { stringResource(R.string.general) })
                                cat.questions?.let { append(" · ").append(stringResource(R.string.questions_n, it)) }
                            }
                            Text(header, style = TempoType.caption.copy(fontSize = TempoType.caption.fontSize * 1.08), color = c.text2)
                            Text(stringResource(R.string.topics_done_of, done, items.size), style = TempoType.heading, color = c.text)
                        }
                        ProgressBar(if (items.isEmpty()) 0f else done / items.size.toFloat(), color, c.track, Modifier.width(90.dp))
                        IconBox(TempoIcons.Edit, stringResource(R.string.edit_category), { editing = TopicsEdit.CategoryE(cat, subject) }, filled = false)
                    }
                }
                if (items.isNotEmpty()) {
                    TempoCard(Modifier.fillMaxWidth().animateContentSize(), padding = PaddingValues(0.dp)) {
                        items.forEachIndexed { i, item ->
                            if (i > 0) Divider()
                            TopicRow(item, state, actions, color) { editing = TopicsEdit.TopicE(item, subject, item.categoryId) }
                        }
                    }
                } else {
                    Text(stringResource(R.string.no_topics_yet), style = TempoType.body, color = c.text2)
                }
                TempoButton(
                    stringResource(R.string.add_topic), { editing = TopicsEdit.TopicE(null, subject, cat.id) },
                    Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = TempoIcons.Plus, height = 48.dp,
                )
            }
        }
    })

    when (val e = editing) {
        is TopicsEdit.TopicE -> TopicSheet(state, e.topic, e.subject, e.categoryId, actions) { editing = null }
        is TopicsEdit.CategoryE -> CategorySheet(state, e.category, e.subject, actions) { editing = null }
        is TopicsEdit.SubjectE -> SubjectSheet(state, e.id, actions) { deleted -> editing = null; if (deleted) subjectId = null }
        null -> Unit
    }
}

@Composable
fun EmptyCard(title: String, text: String, action: String, onAction: () -> Unit) {
    val c = Tempo.colors
    TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = TempoType.heading, color = c.text)
            Text(text, style = TempoType.body, color = c.text2)
            TempoButton(action, onAction, kind = ButtonKind.Primary, icon = TempoIcons.Plus)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TopicRow(item: Topic, state: AppState, actions: AppActions, color: Color, onEdit: () -> Unit) {
    val c = Tempo.colors
    val check = state.checks[item.id]
    val done = check?.done == true
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val arrow by animateFloatAsState(if (expanded) 180f else 0f, label = "arrow")
    Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                indication = ripple(),
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                onLongClick = onEdit,
                onClick = { expanded = !expanded },
            )
            .animateContentSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Pressable(
                { actions.toggleTopic(item.id) }, Modifier.size(32.dp), shape = RoundedCornerShape(8.dp),
                role = Role.Checkbox, pressScale = 0.85f,
                contentDescription = item.name,
            ) { TempoCheckbox(done, color) }
            Column(Modifier.weight(1f).heightIn(min = 32.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    item.name, style = TempoType.bodyStrong, color = if (done) c.text2 else c.text,
                    maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                )
                if (item.details.isNotBlank()) {
                    Text(
                        item.details, style = TempoType.caption.copy(fontWeight = FontWeight.Normal), color = c.text2,
                        maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                val prog = state.topicProgress(item.id)
                if (item.duration.isNotBlank() || item.timeframe.isNotBlank() || prog != null) {
                    ChipFlow {
                        prog?.let { (d, n) -> MetaChip(stringResource(R.string.days_progress, d, n)) }
                        if (item.duration.isNotBlank()) MetaChip(item.duration)
                        if (item.timeframe.isNotBlank()) MetaChip(item.timeframe)
                    }
                }
            }
            Icon(TempoIcons.ChevronDown, null, Modifier.padding(top = 6.dp).size(18.dp).rotate(arrow), tint = c.muted)
        }
        AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Row(Modifier.padding(start = 44.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TempoButton(stringResource(R.string.edit), onEdit, kind = ButtonKind.Soft, icon = TempoIcons.Edit, height = 38.dp)
                TempoButton(stringResource(R.string.delete), { confirmDelete = true }, kind = ButtonKind.Danger, icon = TempoIcons.Trash, height = 38.dp)
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            stringResource(R.string.delete_topic_q, item.name), stringResource(R.string.cannot_undo), stringResource(R.string.delete),
            onConfirm = { actions.deleteTopic(item.id) }, onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun MetaChip(text: String) {
    val c = Tempo.colors
    Text(
        text,
        Modifier
            .background(c.lineSoft, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        style = TempoType.caption, color = c.text2, maxLines = 1, softWrap = false,
    )
}

@Composable
private fun TopicSheet(state: AppState, topic: Topic?, subject: String, categoryId: String, actions: AppActions, onDone: () -> Unit) {
    val c = Tempo.colors
    var name by remember { mutableStateOf(topic?.name.orEmpty()) }
    var details by remember { mutableStateOf(topic?.details.orEmpty()) }
    var duration by remember { mutableStateOf(topic?.duration.orEmpty()) }
    var timeframe by remember { mutableStateOf(topic?.timeframe.orEmpty()) }
    var cat by remember { mutableStateOf(topic?.categoryId ?: categoryId) }
    val categories = state.schedule.categoriesOf(subject)
    TempoSheet(
        title = if (topic == null) stringResource(R.string.add_topic) else stringResource(R.string.edit_topic),
        subtitle = subjectLabel(subject),
        onDismiss = onDone,
        saveEnabled = name.isNotBlank(),
        onSave = {
            actions.saveTopic(
                Topic(
                    id = topic?.id.orEmpty(), subject = subject, categoryId = cat, name = name, details = details,
                    duration = duration, timeframe = timeframe, extraLabel = null,
                    position = topic?.position ?: 0,
                ),
            )
            onDone()
        },
        destructiveLabel = if (topic != null) stringResource(R.string.delete) else null,
        confirmTitle = topic?.let { stringResource(R.string.delete_topic_q, it.name) },
        onDestructive = topic?.let { { actions.deleteTopic(it.id); onDone() } },
    ) {
        TempoTextField(name, { name = it.take(80) }, stringResource(R.string.topic_name), placeholder = stringResource(R.string.topic_placeholder))
        TempoTextField(details, { details = it.take(400) }, stringResource(R.string.topic_details), placeholder = stringResource(R.string.topic_details_hint), singleLine = false)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TempoTextField(duration, { duration = it.take(20) }, stringResource(R.string.duration), Modifier.weight(1f), placeholder = stringResource(R.string.duration_hint))
            TempoTextField(timeframe, { timeframe = it.take(30) }, stringResource(R.string.timeframe), Modifier.weight(1f), placeholder = stringResource(R.string.timeframe_hint))
        }
        if (categories.size > 1) {
            Text(stringResource(R.string.category), style = TempoType.caption, color = c.text2)
            ChipFlow {
                categories.forEach { g ->
                    Pill(g.title.ifBlank { stringResource(R.string.general) }, g.id == cat, { cat = g.id }, height = 36.dp, selectedColor = subjectColor(subject))
                }
            }
        }
    }
}

@Composable
fun CategorySheet(state: AppState, category: Category?, subject: String, actions: AppActions, onDone: () -> Unit) {
    var title by remember { mutableStateOf(category?.title.orEmpty()) }
    var questions by remember { mutableStateOf(category?.questions?.toString().orEmpty()) }
    val count = category?.let { state.schedule.topicsIn(it.id).size } ?: 0
    TempoSheet(
        title = if (category == null) stringResource(R.string.add_category) else stringResource(R.string.edit_category),
        subtitle = subjectLabel(subject),
        onDismiss = onDone,
        saveEnabled = title.isNotBlank() || category != null,
        onSave = { actions.saveCategory(category?.id, subject, title, questions.toIntOrNull()); onDone() },
        destructiveLabel = if (category != null) stringResource(R.string.delete) else null,
        confirmTitle = stringResource(R.string.delete_category_q, title.ifBlank { stringResource(R.string.general) }),
        confirmText = stringResource(R.string.delete_category_text, count),
        onDestructive = category?.let { { actions.deleteCategory(it.id); onDone() } },
    ) {
        TempoTextField(title, { title = it.take(40) }, stringResource(R.string.category_name), placeholder = stringResource(R.string.category_hint))
        TempoTextField(questions, { questions = it.filter(Char::isDigit).take(3) }, stringResource(R.string.question_count), placeholder = stringResource(R.string.optional), keyboardType = KeyboardType.Number)
    }
}
