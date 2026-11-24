package io.legado.app.ui.main.bookshelf

import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import io.legado.app.data.entities.Book
import io.legado.app.help.book.isLocal
import io.legado.app.help.config.AppConfig
import io.legado.app.utils.toTimeAgo

internal fun TextView.bindBookshelfDetail(value: String?, icon: View? = null) {
    if (text.toString() != value.orEmpty()) text = value
    isVisible = !value.isNullOrBlank()
    icon?.isVisible = isVisible
}

internal fun TextView.bindBookshelfUpdateTime(book: Book) {
    val time = if (AppConfig.showLastUpdateTime && !book.isLocal) {
        book.latestChapterTime.toTimeAgo()
    } else {
        null
    }
    bindBookshelfDetail(time)
}
