package com.legomanager.app

import android.app.Application
import com.legomanager.app.data.LegoRepository

class LegoManagerApplication : Application() {
    val repository: LegoRepository by lazy { LegoRepository(this) }
}
