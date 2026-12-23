package com.legomanager.app.data

import android.content.Context
import com.legomanager.app.data.catalog.CatalogDatabase
import com.legomanager.app.data.catalog.SetSummary

class LegoRepository(context: Context) {

    private val catalog = CatalogDatabase.getInstance(context.applicationContext)

    suspend fun prepareCatalog() {
        catalog.ensurePrepared()
    }

    suspend fun searchSets(query: String): List<SetSummary> = catalog.searchSets(query)

    suspend fun getSet(setNum: String): SetSummary? = catalog.getSet(setNum)
}
