package com.sabah.bikhushue

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.slider.Slider

class FortiesHadithActivity : AppCompatActivity() {

    private lateinit var dbHelper: FortiesDatabaseHelper
    private lateinit var prefs: SharedPreferences

    // RecyclerViews & Adapters
    private lateinit var rvBookshelf: RecyclerView
    private lateinit var bookshelfAdapter: HadithBookshelfAdapter
    private lateinit var rvFortiesHadith: RecyclerView
    private lateinit var readerLayoutManager: LinearLayoutManager
    private lateinit var hadithAdapter: FortiesHadithAdapter

    private var allCatalogBooks = mutableListOf<HadithBook>()
    private val displayedBooks = mutableListOf<HadithBook>()
    private val displayedHadiths = mutableListOf<FortiesHadithItem>()

    // UI Elements - Top Bar & Search
    private lateinit var fortiesRoot: RelativeLayout
    private lateinit var cardTopBar: MaterialCardView
    private lateinit var tvFortiesTitle: TextView
    private lateinit var tvFortiesSubtitle: TextView
    private lateinit var btnBackForties: ImageView
    private lateinit var btnReturnToShelf: MaterialCardView
    private lateinit var tvReturnToShelf: TextView
    private lateinit var btnFontSize: ImageView
    private lateinit var btnSearchToggle: ImageView
    private lateinit var cardSearchContainer: MaterialCardView
    private lateinit var etFortiesSearch: EditText
    private lateinit var btnClearSearch: ImageView

    // Category Shelves Chips
    private lateinit var chipAll: MaterialCardView
    private lateinit var tvChipAll: TextView
    private lateinit var chipNawawi: MaterialCardView
    private lateinit var tvChipNawawi: TextView
    private lateinit var chipQudsi: MaterialCardView
    private lateinit var tvChipQudsi: TextView
    private lateinit var chipShah: MaterialCardView
    private lateinit var tvChipShah: TextView
    private lateinit var chipSunan: MaterialCardView
    private lateinit var tvChipSunan: TextView
    private lateinit var chipFavorite: MaterialCardView
    private lateinit var tvChipFavorite: TextView
    private lateinit var ivChipFavHeart: ImageView

    // Continue Reading Hero Card (Bookshelf Mode)
    private lateinit var cardContinueReadingHero: MaterialCardView
    private lateinit var cardHeroBookSpine: MaterialCardView
    private lateinit var tvHeroBookPct: TextView
    private lateinit var tvHeroBookTitle: TextView
    private lateinit var tvHeroStopDetails: TextView
    private lateinit var pbHeroProgress: ProgressBar
    private lateinit var btnHeroContinueReading: MaterialCardView

    // Reader Mode Controls
    private lateinit var cardReaderControlBar: MaterialCardView
    private lateinit var tvReaderCurrentStatus: TextView
    private lateinit var btnReaderChapters: MaterialCardView
    private lateinit var tvReaderChaptersBtn: TextView
    private lateinit var btnReaderJumpHadith: MaterialCardView
    private lateinit var tvReaderJumpBtn: TextView
    private lateinit var llWindowPaginationBar: LinearLayout
    private lateinit var btnPrevWindow: TextView
    private lateinit var tvWindowRangeInfo: TextView
    private lateinit var btnNextWindow: TextView
    private lateinit var pbReaderTopProgress: ProgressBar

    // Empty State
    private lateinit var llEmptyState: LinearLayout
    private lateinit var tvEmptyTitle: TextView
    private lateinit var tvEmptySubtitle: TextView

    // State Variables
    private var isReaderMode = false
    private var currentCategoryTab = TAB_ALL
    private var activeBook: HadithBook? = null
    private var activeChapterFilter: String? = null
    private var activeBookTotalCount = 0
    private var currentWindowOffset = 0
    private var isRestoringScroll = false

    private var currentSearchQuery = ""
    private var isSearchOpen = false
    private var currentFontSizeSp = 18.5f

    companion object {
        const val PREFS_NAME = "forties_hadith_prefs"
        const val KEY_FONT_SIZE = "hadith_font_size"

        // Global Reading Resume Keys
        const val KEY_LAST_BOOK_ID = "last_book_id"
        const val KEY_LAST_BOOK_TITLE = "last_book_title"
        const val KEY_LAST_HADITH_NUMBER = "last_hadith_number"
        const val KEY_LAST_HADITH_INDEX = "last_hadith_index"
        const val KEY_LAST_SCROLL_OFFSET = "last_scroll_offset"
        const val KEY_LAST_TOTAL_COUNT = "last_total_count"
        const val KEY_WAS_READING_BOOK = "was_reading_book"

        private const val PAGE_WINDOW_SIZE = 250

        private const val TAB_ALL = 0
        private const val TAB_FORTIES = 1
        private const val TAB_SAHIHAYN = 2
        private const val TAB_ADAB = 3
        private const val TAB_SUNAN = 4
        private const val TAB_FAVORITE = 5
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_forties_hadith)

        fortiesRoot = findViewById(R.id.fortiesRoot)
        ViewCompat.setOnApplyWindowInsetsListener(fortiesRoot) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            insets
        }

        dbHelper = FortiesDatabaseHelper(this)
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        currentFontSizeSp = prefs.getFloat(KEY_FONT_SIZE, 18.5f)

        initViews()
        setupListeners()
        setupBackNavigation()
        applyTheme()

        BottomBarHelper.setupBottomBar(this, onThemeChanged = { applyTheme() })

        checkDatabaseAndInitialize()
    }

    private fun initViews() {
        cardTopBar = findViewById(R.id.cardTopBar)
        tvFortiesTitle = findViewById(R.id.tvFortiesTitle)
        tvFortiesSubtitle = findViewById(R.id.tvFortiesSubtitle)
        btnBackForties = findViewById(R.id.btnBackForties)
        btnReturnToShelf = findViewById(R.id.btnReturnToShelf)
        tvReturnToShelf = findViewById(R.id.tvReturnToShelf)
        btnFontSize = findViewById(R.id.btnFontSize)
        btnSearchToggle = findViewById(R.id.btnSearchToggle)
        cardSearchContainer = findViewById(R.id.cardSearchContainer)
        etFortiesSearch = findViewById(R.id.etFortiesSearch)
        btnClearSearch = findViewById(R.id.btnClearSearch)

        chipAll = findViewById(R.id.chipAll)
        tvChipAll = findViewById(R.id.tvChipAll)
        chipNawawi = findViewById(R.id.chipNawawi)
        tvChipNawawi = findViewById(R.id.tvChipNawawi)
        chipQudsi = findViewById(R.id.chipQudsi)
        tvChipQudsi = findViewById(R.id.tvChipQudsi)
        chipShah = findViewById(R.id.chipShah)
        tvChipShah = findViewById(R.id.tvChipShah)
        chipSunan = findViewById(R.id.chipSunan)
        tvChipSunan = findViewById(R.id.tvChipSunan)
        chipFavorite = findViewById(R.id.chipFavorite)
        tvChipFavorite = findViewById(R.id.tvChipFavorite)
        ivChipFavHeart = findViewById(R.id.ivChipFavHeart)

        cardContinueReadingHero = findViewById(R.id.cardContinueReadingHero)
        cardHeroBookSpine = findViewById(R.id.cardHeroBookSpine)
        tvHeroBookPct = findViewById(R.id.tvHeroBookPct)
        tvHeroBookTitle = findViewById(R.id.tvHeroBookTitle)
        tvHeroStopDetails = findViewById(R.id.tvHeroStopDetails)
        pbHeroProgress = findViewById(R.id.pbHeroProgress)
        btnHeroContinueReading = findViewById(R.id.btnHeroContinueReading)

        cardReaderControlBar = findViewById(R.id.cardReaderControlBar)
        tvReaderCurrentStatus = findViewById(R.id.tvReaderCurrentStatus)
        btnReaderChapters = findViewById(R.id.btnReaderChapters)
        tvReaderChaptersBtn = findViewById(R.id.tvReaderChaptersBtn)
        btnReaderJumpHadith = findViewById(R.id.btnReaderJumpHadith)
        tvReaderJumpBtn = findViewById(R.id.tvReaderJumpBtn)
        llWindowPaginationBar = findViewById(R.id.llWindowPaginationBar)
        btnPrevWindow = findViewById(R.id.btnPrevWindow)
        tvWindowRangeInfo = findViewById(R.id.tvWindowRangeInfo)
        btnNextWindow = findViewById(R.id.btnNextWindow)
        pbReaderTopProgress = findViewById(R.id.pbReaderTopProgress)

        rvBookshelf = findViewById(R.id.rvBookshelf)
        val screenWidthDp = resources.configuration.screenWidthDp
        val shelfSpanCount = when {
            screenWidthDp >= 800 -> 4
            screenWidthDp >= 520 -> 3
            else -> 2
        }
        rvBookshelf.layoutManager = GridLayoutManager(this, shelfSpanCount)
        bookshelfAdapter = HadithBookshelfAdapter(
            context = this,
            books = displayedBooks,
            prefs = prefs,
            onBookClick = { selectedBook ->
                openBookReader(selectedBook, resumeSavedPosition = true)
            }
        )
        rvBookshelf.adapter = bookshelfAdapter

        rvFortiesHadith = findViewById(R.id.rvFortiesHadith)
        readerLayoutManager = LinearLayoutManager(this)
        rvFortiesHadith.layoutManager = readerLayoutManager

        llEmptyState = findViewById(R.id.llEmptyState)
        tvEmptyTitle = findViewById(R.id.tvEmptyTitle)
        tvEmptySubtitle = findViewById(R.id.tvEmptySubtitle)

        hadithAdapter = FortiesHadithAdapter(
            context = this,
            hadithList = displayedHadiths,
            arabicFontSizeSp = currentFontSizeSp,
            onFavoriteToggle = { item, position ->
                dbHelper.setFavorite(item.id, item.isFavorite)
                if (currentCategoryTab == TAB_FAVORITE && !item.isFavorite) {
                    displayedHadiths.removeAt(position)
                    hadithAdapter.notifyItemRemoved(position)
                    updateEmptyState()
                }
            }
        )
        rvFortiesHadith.adapter = hadithAdapter
    }

    private fun setupListeners() {
        btnBackForties.setOnClickListener {
            handleBackAction()
        }

        btnReturnToShelf.setOnClickListener {
            saveCurrentReadingPosition()
            showBookshelfMode(switchToAllIfFavorite = true)
        }

        btnSearchToggle.setOnClickListener {
            toggleSearch()
        }

        btnClearSearch.setOnClickListener {
            etFortiesSearch.setText("")
        }

        btnFontSize.setOnClickListener {
            showFontSizeDialog()
        }

        // Category Shelves Chips
        chipAll.setOnClickListener { selectCategoryShelf(TAB_ALL) }
        chipNawawi.setOnClickListener { selectCategoryShelf(TAB_FORTIES) }
        chipQudsi.setOnClickListener { selectCategoryShelf(TAB_SAHIHAYN) }
        chipShah.setOnClickListener { selectCategoryShelf(TAB_ADAB) }
        chipSunan.setOnClickListener { selectCategoryShelf(TAB_SUNAN) }
        chipFavorite.setOnClickListener { selectCategoryShelf(TAB_FAVORITE) }

        // Continue Reading Hero Banner click
        val resumeAction = View.OnClickListener {
            val lastBookId = prefs.getInt(KEY_LAST_BOOK_ID, -1)
            val book = allCatalogBooks.find { it.id == lastBookId }
                ?: HadithBook.getCatalogBookById(lastBookId)
            if (book != null) {
                openBookReader(book, resumeSavedPosition = true)
            }
        }
        cardContinueReadingHero.setOnClickListener(resumeAction)
        btnHeroContinueReading.setOnClickListener(resumeAction)

        // Reader Mode Buttons
        btnReaderChapters.setOnClickListener {
            showChaptersDialog()
        }

        btnReaderJumpHadith.setOnClickListener {
            showJumpToHadithDialog()
        }

        btnPrevWindow.setOnClickListener {
            val book = activeBook ?: return@setOnClickListener
            if (currentWindowOffset > 0) {
                val newOffset = (currentWindowOffset - PAGE_WINDOW_SIZE).coerceAtLeast(0)
                loadBookWindow(book, newOffset, targetLocalIndex = 0, targetPixelOffset = 0)
            }
        }

        btnNextWindow.setOnClickListener {
            val book = activeBook ?: return@setOnClickListener
            if (currentWindowOffset + PAGE_WINDOW_SIZE < activeBookTotalCount) {
                val newOffset = currentWindowOffset + PAGE_WINDOW_SIZE
                loadBookWindow(book, newOffset, targetLocalIndex = 0, targetPixelOffset = 0)
            }
        }

        // Live Scroll Listener to Track & Persist Exact Stopping Point
        rvFortiesHadith.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                if (!isRestoringScroll && isReaderMode && activeBook != null && currentSearchQuery.isEmpty()) {
                    updateLiveReaderProgressUI()
                }
            }

            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                super.onScrollStateChanged(recyclerView, newState)
                if (newState == RecyclerView.SCROLL_STATE_IDLE && !isRestoringScroll) {
                    saveCurrentReadingPosition()
                }
            }
        })

        // Search Input Listener
        etFortiesSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentSearchQuery = s?.toString()?.trim() ?: ""
                btnClearSearch.visibility = if (currentSearchQuery.isNotEmpty()) View.VISIBLE else View.GONE
                handleSearchQueryChanged()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackAction()
            }
        })
    }

    private fun handleBackAction() {
        if (isSearchOpen && currentSearchQuery.isNotEmpty()) {
            toggleSearch()
            return
        }
        // Save exact reading state before leaving
        if (isReaderMode && activeBook != null) {
            saveCurrentReadingPosition()
            // Keep KEY_WAS_READING_BOOK = true so returning from Home resumes directly from this stopping point!
            prefs.edit().putBoolean(KEY_WAS_READING_BOOK, true).apply()
        }
        finish()
    }

    override fun onPause() {
        super.onPause()
        if (isReaderMode && activeBook != null) {
            saveCurrentReadingPosition()
        }
    }

    private fun checkDatabaseAndInitialize() {
        allCatalogBooks.clear()
        allCatalogBooks.addAll(dbHelper.getAllLibraryBooks())

        if (!dbHelper.isDatabaseReady()) {
            // Still display the 17-book shelf preview and prompt for one-time cloud download
            showBookshelfMode(switchToAllIfFavorite = false)
            showDownloadPromptDialog()
            return
        }

        // Check if the user exited while reading a specific book -> auto-resume at exact stopping point!
        val wasReadingBook = prefs.getBoolean(KEY_WAS_READING_BOOK, false)
        val lastBookId = prefs.getInt(KEY_LAST_BOOK_ID, -1)
        val requestedBookId = intent.getIntExtra("book_id", -1)

        val targetResumeBookId = when {
            requestedBookId > 0 -> requestedBookId
            wasReadingBook && lastBookId > 0 -> lastBookId
            else -> -1
        }

        if (targetResumeBookId > 0) {
            val targetBook = allCatalogBooks.find { it.id == targetResumeBookId }
            if (targetBook != null) {
                openBookReader(targetBook, resumeSavedPosition = true, showResumeToast = true)
                return
            }
        }

        showBookshelfMode(switchToAllIfFavorite = false)
    }

    /**
     * عرض واجهة رف الكتب (١٧ كتاباً) مع بطاقة متابعة القراءة في الأعلى
     */
    private fun showBookshelfMode(switchToAllIfFavorite: Boolean) {
        isReaderMode = false
        activeBook = null
        activeChapterFilter = null
        prefs.edit().putBoolean(KEY_WAS_READING_BOOK, false).apply()

        if (switchToAllIfFavorite && currentCategoryTab == TAB_FAVORITE) {
            currentCategoryTab = TAB_ALL
        }

        btnReturnToShelf.visibility = View.GONE
        cardReaderControlBar.visibility = View.GONE
        rvFortiesHadith.visibility = View.GONE
        llEmptyState.visibility = View.GONE
        rvBookshelf.visibility = View.VISIBLE

        tvFortiesTitle.text = "مكتبة الأحاديث النبوية"
        tvFortiesSubtitle.text = "رف الكتب الشامل • ١٧ مصنفاً في السنة الشريفة"

        updateChipsUi()
        updateContinueReadingHeroCard()
        filterBookshelfByCategory()
    }

    private fun selectCategoryShelf(tab: Int) {
        currentCategoryTab = tab
        updateChipsUi()

        if (tab == TAB_FAVORITE) {
            openFavoritesReaderMode()
        } else {
            showBookshelfMode(switchToAllIfFavorite = false)
        }
    }

    private fun filterBookshelfByCategory() {
        val filtered = when (currentCategoryTab) {
            TAB_FORTIES -> allCatalogBooks.filter { it.categoryAr == HadithBook.CAT_FORTIES }
            TAB_SAHIHAYN -> allCatalogBooks.filter { it.categoryAr == HadithBook.CAT_SAHIHAYN }
            TAB_ADAB -> allCatalogBooks.filter { it.categoryAr == HadithBook.CAT_ADAB }
            TAB_SUNAN -> allCatalogBooks.filter { it.categoryAr == HadithBook.CAT_SUNAN }
            else -> allCatalogBooks
        }

        val queryFiltered = if (currentSearchQuery.isBlank()) {
            filtered
        } else {
            val clean = HadithDatabaseHelper.normalizeArabic(currentSearchQuery)
            filtered.filter {
                HadithDatabaseHelper.normalizeArabic(it.titleAr).contains(clean) ||
                    HadithDatabaseHelper.normalizeArabic(it.authorAr).contains(clean) ||
                    HadithDatabaseHelper.normalizeArabic(it.descriptionAr).contains(clean)
            }
        }

        bookshelfAdapter.updateBooks(queryFiltered)
    }

    /**
     * تحديث البطاقة العلوية "متابعة القراءة من نقطة توقفك" في وضع رف الكتب
     */
    private fun updateContinueReadingHeroCard() {
        if (isReaderMode || currentSearchQuery.isNotEmpty()) {
            cardContinueReadingHero.visibility = View.GONE
            return
        }

        val lastBookId = prefs.getInt(KEY_LAST_BOOK_ID, -1)
        if (lastBookId <= 0) {
            cardContinueReadingHero.visibility = View.GONE
            return
        }

        val book = allCatalogBooks.find { it.id == lastBookId }
            ?: HadithBook.getCatalogBookById(lastBookId)
        if (book == null) {
            cardContinueReadingHero.visibility = View.GONE
            return
        }

        val savedHadithNum = prefs.getInt("book_${book.id}_hadith_num", prefs.getInt(KEY_LAST_HADITH_NUMBER, 1)).coerceAtLeast(1)
        val savedIndex = prefs.getInt("book_${book.id}_index", prefs.getInt(KEY_LAST_HADITH_INDEX, 0)).coerceAtLeast(0)
        val total = book.length.coerceAtLeast(1)
        val pct = (((savedIndex + 1).toFloat() / total.toFloat()) * 100f).toInt().coerceIn(1, 100)

        cardContinueReadingHero.visibility = View.VISIBLE
        try {
            cardHeroBookSpine.setCardBackgroundColor(Color.parseColor(book.spineColorHex))
        } catch (_: Exception) {}

        tvHeroBookPct.text = "${HadithBookshelfAdapter.toArabicDigits(pct)}٪"
        tvHeroBookTitle.text = book.titleAr
        tvHeroStopDetails.text = "توقفت عند الحديث رقم ${HadithBookshelfAdapter.toArabicDigits(savedHadithNum)} من ${HadithBookshelfAdapter.toArabicDigits(total)}"
        pbHeroProgress.progress = pct
    }

    /**
     * فتح كتاب من الرف واستئناف القراءة من آخر موضع محفوظ فيه تلقائياً
     */
    private fun openBookReader(
        book: HadithBook,
        resumeSavedPosition: Boolean = true,
        showResumeToast: Boolean = false
    ) {
        if (!dbHelper.isDatabaseReady()) {
            showDownloadPromptDialog()
            return
        }

        isReaderMode = true
        activeBook = book
        activeChapterFilter = null
        activeBookTotalCount = dbHelper.getBookHadithCount(book.id).coerceAtLeast(book.length)

        // Update Top Header
        tvFortiesTitle.text = book.titleAr
        tvFortiesSubtitle.text = "${book.authorAr} • ${HadithBookshelfAdapter.toArabicDigits(activeBookTotalCount)} حديث"
        btnReturnToShelf.visibility = View.VISIBLE
        cardContinueReadingHero.visibility = View.GONE
        cardReaderControlBar.visibility = View.VISIBLE
        btnReaderChapters.visibility = View.VISIBLE
        btnReaderJumpHadith.visibility = View.VISIBLE
        tvReaderChaptersBtn.text = "📑 الأبواب"

        rvBookshelf.visibility = View.GONE
        rvFortiesHadith.visibility = View.VISIBLE

        // Retrieve saved position for this book
        val savedIndex = if (resumeSavedPosition) {
            prefs.getInt("book_${book.id}_index", 0).coerceIn(0, (activeBookTotalCount - 1).coerceAtLeast(0))
        } else {
            0
        }
        val savedPixelOffset = if (resumeSavedPosition) {
            prefs.getInt("book_${book.id}_offset", 0)
        } else {
            0
        }
        val savedHadithNum = prefs.getInt("book_${book.id}_hadith_num", 0)

        val windowStart = (savedIndex / PAGE_WINDOW_SIZE) * PAGE_WINDOW_SIZE
        val localIndex = (savedIndex - windowStart).coerceAtLeast(0)

        loadBookWindow(
            book = book,
            windowOffset = windowStart,
            targetLocalIndex = localIndex,
            targetPixelOffset = savedPixelOffset
        )

        // Mark this book as active global choice immediately
        prefs.edit()
            .putInt(KEY_LAST_BOOK_ID, book.id)
            .putString(KEY_LAST_BOOK_TITLE, book.titleAr)
            .putInt(KEY_LAST_TOTAL_COUNT, activeBookTotalCount)
            .putBoolean(KEY_WAS_READING_BOOK, true)
            .apply()

        if (savedHadithNum > 1 || savedIndex > 0) {
            val displayNum = if (savedHadithNum > 0) savedHadithNum else (savedIndex + 1)
            val msg = if (showResumeToast) {
                "🔖 تم استئناف قراءة «${book.titleAr}» من الحديث رقم ${HadithBookshelfAdapter.toArabicDigits(displayNum)}"
            } else {
                "🔖 متابعة «${book.titleAr}» من نقطة توقفك (الحديث ${HadithBookshelfAdapter.toArabicDigits(displayNum)})"
            }
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * تحميل نافذة أحاديث الكتاب واستعادة الموضع الدقيق
     */
    private fun loadBookWindow(
        book: HadithBook,
        windowOffset: Int,
        targetLocalIndex: Int = 0,
        targetPixelOffset: Int = 0
    ) {
        currentWindowOffset = windowOffset
        isRestoringScroll = true

        val items = dbHelper.getHadithsForBook(
            bookId = book.id,
            chapterName = activeChapterFilter,
            limit = PAGE_WINDOW_SIZE,
            offset = windowOffset
        )

        displayedHadiths.clear()
        displayedHadiths.addAll(items)
        hadithAdapter.notifyDataSetChanged()
        updateEmptyState()

        // Setup window pagination bar if book has more than PAGE_WINDOW_SIZE items
        if (activeBookTotalCount > PAGE_WINDOW_SIZE) {
            llWindowPaginationBar.visibility = View.VISIBLE
            val startDisp = windowOffset + 1
            val endDisp = (windowOffset + displayedHadiths.size).coerceAtMost(activeBookTotalCount)
            tvWindowRangeInfo.text = "الأحاديث ${HadithBookshelfAdapter.toArabicDigits(startDisp)} - ${HadithBookshelfAdapter.toArabicDigits(endDisp)} من ${HadithBookshelfAdapter.toArabicDigits(activeBookTotalCount)}"
            btnPrevWindow.alpha = if (windowOffset > 0) 1.0f else 0.35f
            btnPrevWindow.isEnabled = windowOffset > 0
            val hasNext = windowOffset + PAGE_WINDOW_SIZE < activeBookTotalCount
            btnNextWindow.alpha = if (hasNext) 1.0f else 0.35f
            btnNextWindow.isEnabled = hasNext
        } else {
            llWindowPaginationBar.visibility = View.GONE
        }

        rvFortiesHadith.post {
            val safeIndex = targetLocalIndex.coerceIn(0, (displayedHadiths.size - 1).coerceAtLeast(0))
            if (displayedHadiths.isNotEmpty()) {
                readerLayoutManager.scrollToPositionWithOffset(safeIndex, targetPixelOffset)
            }
            isRestoringScroll = false
            updateLiveReaderProgressUI()
            saveCurrentReadingPosition()
        }
    }

    /**
     * تحديث شريط التقدم ورقم الحديث الحالي أثناء القراءة والتمرير
     */
    private fun updateLiveReaderProgressUI() {
        val book = activeBook ?: return
        if (displayedHadiths.isEmpty()) return

        val firstVisiblePos = readerLayoutManager.findFirstVisibleItemPosition()
        if (firstVisiblePos == RecyclerView.NO_POSITION) return

        val currentItem = displayedHadiths.getOrNull(firstVisiblePos) ?: return
        val absoluteIndex = currentWindowOffset + firstVisiblePos
        val total = activeBookTotalCount.coerceAtLeast(1)
        val pct = (((absoluteIndex + 1).toFloat() / total.toFloat()) * 100f).toInt().coerceIn(1, 100)

        val chapterPrefix = if (!activeChapterFilter.isNullOrBlank()) "📑 $activeChapterFilter • " else ""
        tvReaderCurrentStatus.text = "${chapterPrefix}🔖 الحديث ${HadithBookshelfAdapter.toArabicDigits(currentItem.hadithNumber)} من ${HadithBookshelfAdapter.toArabicDigits(total)} (${HadithBookshelfAdapter.toArabicDigits(pct)}٪)"
        pbReaderTopProgress.progress = pct
    }

    /**
     * حفظ اختيار الكتاب ونقطة التوقف الدقيقة (رقم الحديث، ترتيبه، وإزاحة التمرير بالبكسل)
     */
    private fun saveCurrentReadingPosition() {
        val book = activeBook ?: return
        if (!isReaderMode || displayedHadiths.isEmpty() || currentSearchQuery.isNotEmpty()) return
        if (!activeChapterFilter.isNullOrBlank()) return // Keep main book progress accurate across full book

        val firstVisiblePos = readerLayoutManager.findFirstVisibleItemPosition()
        if (firstVisiblePos == RecyclerView.NO_POSITION) return

        val currentItem = displayedHadiths.getOrNull(firstVisiblePos) ?: return
        val firstView = readerLayoutManager.findViewByPosition(firstVisiblePos)
        val pixelOffset = if (firstView != null) firstView.top - rvFortiesHadith.paddingTop else 0
        val absoluteIndex = currentWindowOffset + firstVisiblePos
        val total = activeBookTotalCount.coerceAtLeast(book.length)

        prefs.edit()
            // Global Last State
            .putInt(KEY_LAST_BOOK_ID, book.id)
            .putString(KEY_LAST_BOOK_TITLE, book.titleAr)
            .putInt(KEY_LAST_HADITH_NUMBER, currentItem.hadithNumber)
            .putInt(KEY_LAST_HADITH_INDEX, absoluteIndex)
            .putInt(KEY_LAST_SCROLL_OFFSET, pixelOffset)
            .putInt(KEY_LAST_TOTAL_COUNT, total)
            .putBoolean(KEY_WAS_READING_BOOK, true)
            // Per-Book State
            .putInt("book_${book.id}_hadith_num", currentItem.hadithNumber)
            .putInt("book_${book.id}_index", absoluteIndex)
            .putInt("book_${book.id}_offset", pixelOffset)
            .putInt("book_${book.id}_total", total)
            .putLong("book_${book.id}_timestamp", System.currentTimeMillis())
            .apply()
    }

    /**
     * عرض المفضلة من جميع الكتب الـ 17
     */
    private fun openFavoritesReaderMode() {
        isReaderMode = true
        activeBook = null
        activeChapterFilter = null

        tvFortiesTitle.text = "الأحاديث المفضلة ❤️"
        tvFortiesSubtitle.text = "مختاراتك المحفوظة من جميع كتب المكتبة"
        btnReturnToShelf.visibility = View.VISIBLE
        cardContinueReadingHero.visibility = View.GONE
        cardReaderControlBar.visibility = View.GONE

        rvBookshelf.visibility = View.GONE
        rvFortiesHadith.visibility = View.VISIBLE

        displayedHadiths.clear()
        if (dbHelper.isDatabaseReady()) {
            displayedHadiths.addAll(dbHelper.getAllFavoriteHadiths())
        }
        hadithAdapter.notifyDataSetChanged()
        updateEmptyState()
        rvFortiesHadith.scrollToPosition(0)
    }

    /**
     * نافذة فهرس الأبواب للكتاب المفتوح
     */
    private fun showChaptersDialog() {
        val book = activeBook ?: return
        val chapters = dbHelper.getChaptersForBook(book.id)
        if (chapters.isEmpty()) {
            Toast.makeText(this, "هذا الكتاب مرتب مباشرة حسب أرقام الأحاديث", Toast.LENGTH_SHORT).show()
            return
        }

        val items = mutableListOf<String>()
        items.add("📚 كل أبواب الكتاب (${HadithBookshelfAdapter.toArabicDigits(book.length)} حديث)")
        chapters.forEachIndexed { idx, ch ->
            items.add("${HadithBookshelfAdapter.toArabicDigits(idx + 1)}. ${ch.chapterName} (${HadithBookshelfAdapter.toArabicDigits(ch.hadithCount)})")
        }

        AlertDialog.Builder(this)
            .setTitle("📑 أبواب «${book.titleAr}»")
            .setItems(items.toTypedArray()) { _, which ->
                if (which == 0) {
                    activeChapterFilter = null
                    tvReaderChaptersBtn.text = "📑 الأبواب"
                    activeBookTotalCount = dbHelper.getBookHadithCount(book.id).coerceAtLeast(book.length)
                    loadBookWindow(book, 0, 0, 0)
                } else {
                    val chosen = chapters[which - 1]
                    activeChapterFilter = chosen.chapterName
                    tvReaderChaptersBtn.text = "📑 ${chosen.chapterName.take(14)}.."
                    activeBookTotalCount = chosen.hadithCount
                    loadBookWindow(book, 0, 0, 0)
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    /**
     * نافذة الانتقال السريع إلى رقم حديث داخل الكتاب
     */
    private fun showJumpToHadithDialog() {
        val book = activeBook ?: return
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "أدخل رقم الحديث (١ - ${HadithBookshelfAdapter.toArabicDigits(book.length)})"
            gravity = Gravity.CENTER
            setPadding(40, 32, 40, 32)
        }

        AlertDialog.Builder(this)
            .setTitle("🔢 الانتقال لحديث في «${book.titleAr}»")
            .setView(input)
            .setPositiveButton("انتقال") { _, _ ->
                val targetNum = input.text?.toString()?.trim()?.toIntOrNull()
                if (targetNum != null && targetNum > 0) {
                    activeChapterFilter = null
                    tvReaderChaptersBtn.text = "📑 الأبواب"
                    activeBookTotalCount = dbHelper.getBookHadithCount(book.id).coerceAtLeast(book.length)
                    val targetIdx = dbHelper.getHadithIndexInBook(book.id, targetNum)
                    val windowStart = (targetIdx / PAGE_WINDOW_SIZE) * PAGE_WINDOW_SIZE
                    val localIdx = (targetIdx - windowStart).coerceAtLeast(0)
                    loadBookWindow(book, windowStart, localIdx, 0)
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun handleSearchQueryChanged() {
        if (currentSearchQuery.isEmpty()) {
            if (isReaderMode) {
                val book = activeBook
                if (book != null) {
                    openBookReader(book, resumeSavedPosition = true)
                } else if (currentCategoryTab == TAB_FAVORITE) {
                    openFavoritesReaderMode()
                } else {
                    showBookshelfMode(switchToAllIfFavorite = false)
                }
            } else {
                updateContinueReadingHeroCard()
                filterBookshelfByCategory()
            }
            return
        }

        // If user is in Bookshelf mode and types a book name, filter books first;
        // if no book matches or user is in Reader mode, search Hadith texts!
        if (!isReaderMode) {
            val clean = HadithDatabaseHelper.normalizeArabic(currentSearchQuery)
            val matchingBooks = allCatalogBooks.filter {
                HadithDatabaseHelper.normalizeArabic(it.titleAr).contains(clean) ||
                    HadithDatabaseHelper.normalizeArabic(it.authorAr).contains(clean)
            }
            if (matchingBooks.isNotEmpty()) {
                rvBookshelf.visibility = View.VISIBLE
                rvFortiesHadith.visibility = View.GONE
                llEmptyState.visibility = View.GONE
                cardContinueReadingHero.visibility = View.GONE
                bookshelfAdapter.updateBooks(matchingBooks)
                return
            }
        }

        // Search inside Hadiths (either within activeBook or across all 17 books)
        if (!dbHelper.isDatabaseReady()) return

        rvBookshelf.visibility = View.GONE
        cardContinueReadingHero.visibility = View.GONE
        rvFortiesHadith.visibility = View.VISIBLE
        btnReturnToShelf.visibility = View.VISIBLE

        val results = dbHelper.searchInLibrary(
            query = currentSearchQuery,
            bookId = activeBook?.id,
            limit = 150
        )
        displayedHadiths.clear()
        displayedHadiths.addAll(results)
        hadithAdapter.notifyDataSetChanged()
        updateEmptyState()
        rvFortiesHadith.scrollToPosition(0)
    }

    private fun showDownloadPromptDialog() {
        AlertDialog.Builder(this)
            .setTitle("تنزيل مكتبة الأحاديث النبوية 📥")
            .setMessage("تتضمن المكتبة ١٧ كتاباً من أمهات كتب السنة النبوية (أكثر من ٥٠ ألف حديث شريف).\n\nهل ترغب في تنزيل قاعدة البيانات السحابية لمرة واحدة فقط لتعمل المكتبة بالكامل دون إنترنت؟")
            .setPositiveButton("تنزيل الآن") { _, _ ->
                startDownloadDatabase()
            }
            .setNegativeButton("تصفح الرفوف أولاً") { dialog, _ ->
                dialog.dismiss()
            }
            .setCancelable(true)
            .show()
    }

    private fun startDownloadDatabase() {
        val dialogView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 36, 48, 28)
        }
        val tvStatus = TextView(this).apply {
            text = "بدء الاتصال بالسحابة..."
            textSize = 13.5f
            setTextColor(Color.parseColor("#2E5B42"))
            setPadding(0, 0, 0, 20)
        }
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            isIndeterminate = false
        }
        dialogView.addView(tvStatus)
        dialogView.addView(progressBar)

        val progressDialog = AlertDialog.Builder(this)
            .setTitle("جاري تنزيل مكتبة الأحاديث 📥")
            .setView(dialogView)
            .setCancelable(false)
            .create()

        progressDialog.show()

        DatabaseDownloader.downloadHadithDb(
            context = this,
            onProgress = { status, pct ->
                tvStatus.text = status
                progressBar.progress = pct
            },
            onComplete = { success ->
                progressDialog.dismiss()
                if (success && dbHelper.isDatabaseReady()) {
                    Toast.makeText(this, "تم تجهيز مكتبة الأحاديث النبوية (١٧ كتاباً) بنجاح! 📚✨", Toast.LENGTH_LONG).show()
                    allCatalogBooks.clear()
                    allCatalogBooks.addAll(dbHelper.getAllLibraryBooks())
                    showBookshelfMode(switchToAllIfFavorite = false)
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("تنبيه")
                        .setMessage("تعذر استكمال تنزيل قاعدة بيانات الأحاديث. يرجى التحقق من اتصال الإنترنت والمحاولة لاحقاً.")
                        .setPositiveButton("إعادة المحاولة") { _, _ -> startDownloadDatabase() }
                        .setNegativeButton("إغلاق", null)
                        .show()
                }
            }
        )
    }

    private fun toggleSearch() {
        isSearchOpen = !isSearchOpen
        if (isSearchOpen) {
            cardSearchContainer.visibility = View.VISIBLE
            etFortiesSearch.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(etFortiesSearch, InputMethodManager.SHOW_IMPLICIT)
        } else {
            cardSearchContainer.visibility = View.GONE
            etFortiesSearch.setText("")
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(etFortiesSearch.windowToken, 0)
        }
    }

    private fun updateChipsUi() {
        val theme = ThemeHelper.getThemeColors(this)
        val activeBg = Color.parseColor("#2E5B42")
        val activeText = Color.WHITE
        val inactiveBg = theme.cardBg
        val inactiveText = if (theme.isDark) Color.parseColor("#B0BEC5") else Color.parseColor("#2E5B42")

        fun setChipStyle(card: MaterialCardView, tv: TextView, isActive: Boolean) {
            if (isActive) {
                card.setCardBackgroundColor(activeBg)
                card.strokeColor = Color.parseColor("#D4AF37")
                tv.setTextColor(activeText)
                tv.setTypeface(tv.typeface, android.graphics.Typeface.BOLD)
            } else {
                card.setCardBackgroundColor(inactiveBg)
                card.strokeColor = theme.stroke
                tv.setTextColor(inactiveText)
                tv.setTypeface(tv.typeface, android.graphics.Typeface.NORMAL)
            }
        }

        setChipStyle(chipAll, tvChipAll, currentCategoryTab == TAB_ALL && !isReaderMode)
        setChipStyle(chipNawawi, tvChipNawawi, currentCategoryTab == TAB_FORTIES && !isReaderMode)
        setChipStyle(chipQudsi, tvChipQudsi, currentCategoryTab == TAB_SAHIHAYN && !isReaderMode)
        setChipStyle(chipShah, tvChipShah, currentCategoryTab == TAB_ADAB && !isReaderMode)
        setChipStyle(chipSunan, tvChipSunan, currentCategoryTab == TAB_SUNAN && !isReaderMode)
        setChipStyle(chipFavorite, tvChipFavorite, currentCategoryTab == TAB_FAVORITE)

        if (currentCategoryTab == TAB_FAVORITE) {
            ivChipFavHeart.setColorFilter(Color.WHITE)
        } else {
            ivChipFavHeart.setColorFilter(Color.parseColor("#E53935"))
        }
    }

    private fun updateEmptyState() {
        if (!isReaderMode && currentSearchQuery.isEmpty()) {
            llEmptyState.visibility = View.GONE
            return
        }
        if (displayedHadiths.isEmpty()) {
            llEmptyState.visibility = View.VISIBLE
            rvFortiesHadith.visibility = View.GONE
            if (currentCategoryTab == TAB_FAVORITE) {
                tvEmptyTitle.text = "لا توجد أحاديث في المفضلة"
                tvEmptySubtitle.text = "انقر على رمز القلب ❤️ في أي حديث داخل الكتب لإضافته هنا"
            } else if (currentSearchQuery.isNotEmpty()) {
                tvEmptyTitle.text = "لا توجد نتائج مطابقة لـ '$currentSearchQuery'"
                tvEmptySubtitle.text = "جرب البحث بكلمات أخرى أو العودة لرف الكتب"
            } else {
                tvEmptyTitle.text = "لا توجد أحاديث لعرضها"
                tvEmptySubtitle.text = ""
            }
        } else {
            llEmptyState.visibility = View.GONE
            rvFortiesHadith.visibility = View.VISIBLE
        }
    }

    private fun showFontSizeDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_font_size, null)
        val slider = dialogView.findViewById<Slider>(R.id.sliderFontSize)
        val tvPreview = dialogView.findViewById<TextView>(R.id.tvFontPreview)

        tvPreview.text = "« إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى »"
        slider.value = currentFontSizeSp.coerceIn(14f, 32f)
        tvPreview.textSize = currentFontSizeSp

        slider.addOnChangeListener { _, value, _ ->
            tvPreview.textSize = value
        }

        AlertDialog.Builder(this)
            .setTitle("حجم خط الأحاديث")
            .setView(dialogView)
            .setPositiveButton("حفظ") { _, _ ->
                currentFontSizeSp = slider.value
                hadithAdapter.setFontSize(currentFontSizeSp)
                prefs.edit().putFloat(KEY_FONT_SIZE, currentFontSizeSp).apply()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun applyTheme() {
        val theme = ThemeHelper.getThemeColors(this)
        ThemeHelper.applySystemWindowsColors(this)

        fortiesRoot.setBackgroundColor(theme.bg)

        val windowInsetsController = WindowInsetsControllerCompat(window, window.decorView)
        windowInsetsController.isAppearanceLightStatusBars = !theme.isDark
        windowInsetsController.isAppearanceLightNavigationBars = !theme.isDark

        cardTopBar.setCardBackgroundColor(theme.cardBg)
        cardTopBar.strokeColor = theme.stroke

        val primaryTitleColor = if (theme.isDark) Color.WHITE else Color.parseColor("#2E5B42")
        val subColor = if (theme.isDark) Color.parseColor("#FEF3C7") else Color.parseColor("#8B7355")

        tvFortiesTitle.setTextColor(primaryTitleColor)
        tvFortiesSubtitle.setTextColor(subColor)

        btnBackForties.setColorFilter(theme.stroke)
        btnFontSize.setColorFilter(theme.stroke)
        btnSearchToggle.setColorFilter(theme.stroke)

        btnReturnToShelf.setCardBackgroundColor(if (theme.isDark) Color.parseColor("#243B30") else Color.parseColor("#142E5B42"))
        tvReturnToShelf.setTextColor(if (theme.isDark) Color.parseColor("#FFE082") else Color.parseColor("#2E5B42"))

        cardReaderControlBar.setCardBackgroundColor(theme.cardBg)
        cardReaderControlBar.strokeColor = theme.stroke
        tvReaderCurrentStatus.setTextColor(primaryTitleColor)
        tvReaderChaptersBtn.setTextColor(primaryTitleColor)
        tvReaderJumpBtn.setTextColor(subColor)

        cardSearchContainer.setCardBackgroundColor(theme.cardBg)
        cardSearchContainer.strokeColor = theme.stroke
        etFortiesSearch.setTextColor(if (theme.isDark) Color.WHITE else Color.parseColor("#212121"))
        etFortiesSearch.setHintTextColor(if (theme.isDark) Color.parseColor("#80FFFFFF") else Color.parseColor("#9E9E9E"))

        updateChipsUi()
        bookshelfAdapter.notifyDataSetChanged()
        hadithAdapter.notifyDataSetChanged()
    }
}
