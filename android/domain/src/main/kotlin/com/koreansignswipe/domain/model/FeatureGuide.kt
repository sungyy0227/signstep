package com.koreansignswipe.domain.model

/** Local, language-independent guide identities; bump a key only when a guide needs to be shown again. */
enum class FeatureGuide(val key: String) {
    BROWSE("v1.browse"), WORDS("v1.words"), SAVED_SIGNS("v1.saved-signs"),
    CALENDAR("v1.calendar"), QUIZ("v1.quiz"), MISSIONS("v1.missions"), INTERPRET("v1.interpret"),
}
