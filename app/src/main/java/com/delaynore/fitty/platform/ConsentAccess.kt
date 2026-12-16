package com.delaynore.fitty.platform

import android.content.Context
import com.delaynore.fitty.domain.ConsentRequirements
import com.delaynore.fitty.domain.ConsentRevisions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

internal class ConsentAccess(
    context: Context,
    private val requirements: ConsentRequirements?,
) {
    val currentRevisions get() = requirements?.current
    val requiredRevisions get() = requirements?.required

    private val preferences = context.getSharedPreferences("fitty.consent", Context.MODE_PRIVATE)
    private val access = MutableStateFlow(requiredRevisions?.let { readAcceptance().meets(it) } == true)
    val canUseFitty = access.asStateFlow()

    suspend fun acceptCurrent(): Boolean {
        val revisions = currentRevisions ?: return false
        return withContext(Dispatchers.IO) {
            val saved = preferences.edit()
                .putInt(TERMS, revisions.terms)
                .putInt(PRIVACY_POLICY, revisions.privacyPolicy)
                .putInt(SAFETY, revisions.safety)
                .commit()
            if (saved) access.value = true
            saved
        }
    }

    private fun readAcceptance(): ConsentRevisions {
        val saved = preferences.all
        return ConsentRevisions(
            terms = saved[TERMS] as? Int ?: 0,
            privacyPolicy = saved[PRIVACY_POLICY] as? Int ?: 0,
            safety = saved[SAFETY] as? Int ?: 0,
        )
    }

    private companion object {
        const val TERMS = "terms"
        const val PRIVACY_POLICY = "privacy_policy"
        const val SAFETY = "safety"
    }
}
