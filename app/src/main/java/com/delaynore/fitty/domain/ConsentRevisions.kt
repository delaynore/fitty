package com.delaynore.fitty.domain

internal data class ConsentRevisions(val terms: Int, val privacyPolicy: Int, val safety: Int) {
    fun meets(required: ConsentRevisions): Boolean =
        terms >= required.terms && privacyPolicy >= required.privacyPolicy && safety >= required.safety
}

internal data class ConsentRequirements(val current: ConsentRevisions, val required: ConsentRevisions)
