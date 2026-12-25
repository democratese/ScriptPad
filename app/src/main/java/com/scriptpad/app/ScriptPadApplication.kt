package com.scriptpad.app

import android.app.Application
import com.scriptpad.app.data.ScreenplayRepository
import com.scriptpad.app.data.local.ScriptPadDatabase

class ScriptPadApplication : Application() {
    val database: ScriptPadDatabase by lazy {
        ScriptPadDatabase.getInstance(this)
    }

    val repository: ScreenplayRepository by lazy {
        ScreenplayRepository(database.screenplayDao())
    }
}
