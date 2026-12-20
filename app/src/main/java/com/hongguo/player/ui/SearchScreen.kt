package com.hongguo.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.hongguo.player.data.AppConfig
import com.hongguo.player.data.CategoryItem
import com.hongguo.player.data.DramaItem
import com.hongguo.player.data.SourceItem
import com.hongguo.player.network.BugReporter
import com.hongguo.player.network.HongguoApi
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    config: AppConfig,
    api: HongguoApi,
    bugReporter: BugReporter? = null,
    refreshTrigger: Int,
    onOpenDrama: (DramaItem) -> Unit,
    onGoSettings: () -> Unit,
    onSourceChanged: () -> Unit = {},
) {
    var sources by remember { mutableStateOf<List<SourceItem>>(emptyList()) }
    var activeSourceId by remember { mutableStateOf("hongguo") }
    var showSourceSheet by remember { mutableStateOf(false) }

    var categories by remember { mutableStateOf<List<CategoryItem>>(emptyList()) }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeSearch by remember { mutableStateOf<String?>(null) }
    var searchHistory by remember { mutableStateOf(config.getSearchHistory()) }
    var dramas by remember { mutableStateOf<List<DramaItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(1) }

    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    fun loadData(catId: String?, query: String?, targetPage: Int) {
        scope.launch {
            loading = true
            errorMsg = null
            if (!query.isNullOrBlank()) {
                val res = api.search(query, targetPage)
                loading = false
                res.onSuccess { list ->
                    dramas = if (targetPage == 1) list else dramas + list
                }.onFailure {
                    errorMsg = it.message ?: "搜索失败"
                    bugReporter?.reportErrorAsync("search", "搜索失败($query): $errorMsg", it)
                }
            } else if (catId != null) {
                val res = api.fetchCategory(catId, targetPage)
                loading = false
                res.onSuccess { resp ->
                    dramas = if (targetPage == 1) resp.items else dramas + resp.items
                }.onFailure {
                    errorMsg = it.message ?: "加载分类失败"
                    bugReporter?.reportErrorAsync("category", "加载分类失败($catId): $errorMsg", it)
                }
            } else {
                val res = api.fetchHome(targetPage)
                loading = false
                res.onSuccess { resp ->
                    if (resp.classes.isNotEmpty()) categories = resp.classes
                    dramas = if (targetPage == 1) resp.items else dramas + resp.items
                }.onFailure {
                    errorMsg = it.message ?: "无法连接服务器，请检查设置"
                    bugReporter?.reportErrorAsync("discover_home", "剧库首页加载失败: $errorMsg", it)
                }
            }
        }
    }

    fun executeSearch(keyword: String) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        keyboard?.hide()
        searchQuery = clean
        activeSearch = clean
        config.addSearchHistory(clean)
        searchHistory = config.getSearchHistory()
        page = 1
        loadData(selectedCategoryId, clean, 1)
    }

    LaunchedEffect(refreshTrigger) {
        page = 1
        loadData(selectedCategoryId, activeSearch, 1)
        api.fetchSources().onSuccess { (active, list) ->
            activeSourceId = active
            sources = list
        }
    }

    val activeSourceName = sources.firstOrNull { it.id == activeSourceId }?.name ?: "红果短剧"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0D))
            .padding(top = 6.dp)
    ) {
        // Hongguo-style top header: Brand + compact search capsule + source switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "多巴胺",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            // Sleek Hongguo-style pill search input
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(Color(0xFF1A1A20))
                    .padding(start = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = Color(0xFF8A8A96),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "搜索热门短剧、男频、女频...",
                            color = Color(0xFF70707C),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                        cursorBrush = SolidColor(Color(0xFFFF3B5C)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { executeSearch(searchQuery) }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty() || activeSearch != null) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "清除",
                        tint = Color(0xFF9898A4),
                        modifier = Modifier
                            .size(18.dp)
                            .clickable {
                                searchQuery = ""
                                activeSearch = null
                                page = 1
                                loadData(selectedCategoryId, null, 1)
                            }
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Surface(
                    color = Color(0xFFFF3B5C),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.clickable { executeSearch(searchQuery) }
                ) {
                    Text(
                        text = "搜索",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            // Compact source switcher pill
            Surface(
                color = Color(0xFF1A1A20),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.clickable {
                    scope.launch {
                        api.fetchSources().onSuccess { (active, list) ->
                            activeSourceId = active
                            sources = list
                        }
                    }
                    showSourceSheet = true
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = activeSourceName.take(4),
                        fontSize = 11.sp,
                        color = Color(0xFFE0E0E8),
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = Color(0xFF9898A4),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Search History chips
        if (searchHistory.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "搜索记录",
                        color = Color(0xFF8A8A96),
                        fontSize = 12.sp
                    )
                    Text(
                        text = "清空",
                        color = Color(0xFF70707C),
                        fontSize = 12.sp,
                        modifier = Modifier.clickable {
                            config.clearSearchHistory()
                            searchHistory = emptyList()
                        }
                    )
                }
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    searchHistory.forEach { term ->
                        Surface(
                            color = Color(0xFF1A1A20),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.clickable { executeSearch(term) }
                        ) {
                            Text(
                                text = term,
                                color = Color(0xFFDCDCE4),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        // Hongguo-style borderless category tabs with coral bottom pill indicator
        if (categories.isNotEmpty() && activeSearch == null) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                item {
                    HongguoCategoryTab(
                        label = "推荐",
                        selected = selectedCategoryId == null,
                        onClick = {
                            selectedCategoryId = null
                            page = 1
                            loadData(null, null, 1)
                        }
                    )
                }
                items(categories, key = { it.id }) { cat ->
                    HongguoCategoryTab(
                        label = cat.name,
                        selected = selectedCategoryId == cat.id,
                        onClick = {
                            selectedCategoryId = cat.id
                            page = 1
                            loadData(cat.id, null, 1)
                        }
                    )
                }
            }
        }

        // Content area: 3-column Hongguo poster grid
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                loading && dramas.isEmpty() -> {
                    CircularProgressIndicator(
                        color = Color(0xFFFF3B5C),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                errorMsg != null && dramas.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(errorMsg!!, color = Color.White, fontSize = 14.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { loadData(selectedCategoryId, activeSearch, 1) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF3B5C))
                            ) {
                                Text("重试")
                            }
                            Button(
                                onClick = onGoSettings,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A59F7))
                            ) {
                                Text("前往设置")
                            }
                        }
                    }
                }

                dramas.isEmpty() -> {
                    Text(
                        "暂无相关短剧",
                        color = Color(0xFF8A8A96),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(dramas, key = { "${it.id}_${it.title}" }) { item ->
                            HongguoPosterCard(
                                drama = item,
                                coverUrl = item.cover,
                                onClick = { onOpenDrama(item) }
                            )
                        }

                        if (!loading) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        color = Color(0xFF1C1C22),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.clickable {
                                            page += 1
                                            loadData(selectedCategoryId, activeSearch, page)
                                        }
                                    ) {
                                        Text(
                                            text = "加载更多",
                                            color = Color(0xFFD0D0DC),
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            containerColor = Color(0xFF18181C),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = null,
                        tint = Color(0xFFFF3B5C)
                    )
                    Text(
                        text = "切换内容片源",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (sources.isEmpty()) {
                    Text(
                        text = "正在加载片源列表...",
                        color = Color(0xFF9E9EA8),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    sources.forEach { src ->
                        val selected = src.id == activeSourceId
                        Surface(
                            color = if (selected) Color(0xFF2A1820) else Color(0xFF22222A),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showSourceSheet = false
                                    if (!selected) {
                                        scope.launch {
                                            api.setActiveSource(src.id).onSuccess {
                                                activeSourceId = src.id
                                                selectedCategoryId = null
                                                activeSearch = null
                                                searchQuery = ""
                                                page = 1
                                                loadData(null, null, 1)
                                                onSourceChanged()
                                            }
                                        }
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = src.name,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    if (src.version.isNotBlank()) {
                                        Text(
                                            text = "源标识：${src.id} · v${src.version}",
                                            color = Color(0xFF9E9EA8),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                if (selected) {
                                    Surface(
                                        color = Color(0xFFFF3B5C),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "当前",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun HongguoCategoryTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            fontSize = if (selected) 16.sp else 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) Color.White else Color(0xFF8A8A96)
        )
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(3.dp)
                .clip(CircleShape)
                .background(if (selected) Color(0xFFFF3B5C) else Color.Transparent)
        )
    }
}

@Composable
private fun HongguoPosterCard(
    drama: DramaItem,
    coverUrl: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1A1A20))
        ) {
            AsyncImage(
                model = coverUrl,
                contentDescription = drama.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Subtle bottom vignette
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xBB000000))
                        )
                    )
            )
            if (drama.remarks.isNotBlank()) {
                Surface(
                    color = Color(0x99000000),
                    shape = RoundedCornerShape(bottomStart = 8.dp),
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Text(
                        text = drama.remarks,
                        color = Color(0xFFFFD43B),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
        Text(
            text = drama.title,
            color = Color(0xFFF0F0F5),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            lineHeight = 17.sp,
            overflow = TextOverflow.Ellipsis
        )
    }
}
