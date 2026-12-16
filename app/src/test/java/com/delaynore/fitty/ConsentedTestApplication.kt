package com.delaynore.fitty

import kotlinx.coroutines.runBlocking

open class ConsentedTestApplication : FittyApplication() {
    override fun onCreate() {
        super.onCreate()
        runBlocking { check(consentAccess.acceptCurrent()) }
    }
}
