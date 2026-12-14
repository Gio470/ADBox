package dev.adbox.toolkit

import dev.adbox.fina.data.app
import android.app.Application
import com.itos.coui.material3.CouiMaterial3Style
import com.itos.coui.theme.Coui
import dev.adbox.toolkit.model.ADBoxViewModel

class ADBoxApplication : Application() {
    /** Application-owned sessions survive closing/reopening the activity. */
    val model: ADBoxViewModel by lazy { ADBoxViewModel(this) }

    override fun onCreate() {
        super.onCreate()
        app = this
        Coui.initialize(defaultStyle = CouiMaterial3Style())
    }
}
