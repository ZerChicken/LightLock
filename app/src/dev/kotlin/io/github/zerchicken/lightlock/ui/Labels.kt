package io.github.zerchicken.lightlock.ui

import androidx.annotation.StringRes
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.cases.CaseStatus

@StringRes
fun CaseStatus.labelRes(): Int = when (this) {
    CaseStatus.TO_TEST -> R.string.status_todo
    CaseStatus.IN_PROGRESS -> R.string.status_doing
    CaseStatus.OK -> R.string.status_ok
    CaseStatus.TO_FIX -> R.string.status_fix
    CaseStatus.DECISION -> R.string.status_decision
    CaseStatus.OUT_OF_SCOPE -> R.string.status_out
}
