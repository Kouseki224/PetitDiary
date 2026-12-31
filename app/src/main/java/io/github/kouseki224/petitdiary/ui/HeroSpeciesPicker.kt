package io.github.kouseki224.petitdiary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kouseki224.petitdiary.data.Category
import io.github.kouseki224.petitdiary.data.Quality
import io.github.kouseki224.petitdiary.data.Species
import io.github.kouseki224.petitdiary.ui.components.AppIcons
import io.github.kouseki224.petitdiary.ui.components.QualityCatalogIcon
import io.github.kouseki224.petitdiary.ui.components.pressClickable
import io.github.kouseki224.petitdiary.ui.theme.LocalDiaryTokens
import io.github.kouseki224.petitdiary.ui.theme.pillShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeroSpeciesPickerSheet(
    title: String,
    subtitle: String,
    all: List<Species>,
    categoryFilter: String?,
    selectedId: String?,
    defaultId: String?,
    onSelect: (Species) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalDiaryTokens.current
    val focusManager = LocalFocusManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("all") }
    val activeCategory = categoryFilter ?: category
    val list = remember(all, activeCategory, query) {
        val q = query.trim()
        all.filter { s ->
            (activeCategory == "all" || s.category == activeCategory) && (
                q.isEmpty() || s.name.contains(q, ignoreCase = true) ||
                    s.aliases.any { it.contains(q, ignoreCase = true) } ||
                    s.location?.contains(q, ignoreCase = true) == true ||
                    s.season?.contains(q, ignoreCase = true) == true
                )
        }
    }
    val canReset = !defaultId.isNullOrBlank() && selectedId != defaultId

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.outline),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 2.dp, bottom = 14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = tokens.titleFont,
                        color = tokens.ink,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, fontSize = 10.5.sp, color = tokens.muted, lineHeight = 15.sp)
                }
                if (canReset) {
                    Row(
                        Modifier
                            .pressClickable(pressedScale = 0.94f, onClick = onReset)
                            .clip(pillShape())
                            .background(tokens.surface2)
                            .border(1.dp, tokens.line, pillShape())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("恢复默认", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primary)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(50))
                    .background(tokens.surface2)
                    .border(1.dp, tokens.line, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Search, null, Modifier.size(15.dp), tint = tokens.muted)
                Spacer(Modifier.width(7.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("搜索物种名称 / 别名 / 产地 / 季节", fontSize = 11.sp, color = tokens.muted)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 12.sp, color = tokens.ink),
                        cursorBrush = SolidColor(tokens.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        Modifier
                            .pressClickable(pressedScale = 0.9f) { query = "" }
                            .clip(CircleShape)
                            .background(tokens.line.copy(alpha = 0.5f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text("×", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.ink)
                    }
                }
            }
            if (categoryFilter == null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val options = listOf("all" to "全部") + Category.ALL.map { it to Category.label(it) }
                    options.forEach { (key, label) ->
                        val on = category == key
                        Row(
                            Modifier
                                .pressClickable(pressedScale = 0.94f) { category = key }
                                .clip(pillShape())
                                .background(if (on) tokens.primary else tokens.surface2)
                                .border(1.dp, if (on) tokens.primary else tokens.line, pillShape())
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (on) tokens.onPrimary else tokens.muted,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "共 ${list.size} 种",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.muted,
                )
                Spacer(Modifier.weight(1f))
                Text("点击图标立即更换", fontSize = 9.5.sp, color = tokens.muted)
            }
            Spacer(Modifier.height(5.dp))
            if (list.isEmpty()) {
                Box(
                    Modifier.fillMaxWidth().height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (all.isEmpty()) "图鉴加载中…" else "没有找到匹配的物种",
                        fontSize = 12.sp,
                        color = tokens.muted,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxWidth().height(if (imeOpen) 240.dp else 420.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(list, key = { _, s -> s.id }) { _, species ->
                        val selected = species.id == selectedId
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .pressClickable(pressedScale = 0.94f) { onSelect(species) }
                                .padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (selected) tokens.primarySoft else tokens.surface2)
                                    .border(
                                        if (selected) 2.dp else 1.dp,
                                        if (selected) tokens.primary else tokens.line.copy(alpha = 0.7f),
                                        RoundedCornerShape(18.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                QualityCatalogIcon(species.iconPath, species.quality, 58.dp)
                                if (selected) {
                                    Box(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(15.dp)
                                            .clip(CircleShape)
                                            .background(tokens.primary),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("✓", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = tokens.onPrimary)
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                species.name,
                                fontSize = 9.5.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (selected) tokens.primary else tokens.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                "${Category.label(species.category)} · ${Quality.label(species.quality ?: Quality.UNKNOWN)}",
                                fontSize = 8.sp,
                                color = tokens.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
