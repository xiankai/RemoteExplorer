package com.bespectacledcyborg.remoteexplorer.data

import com.hierynomus.mserref.NtStatus
import com.hierynomus.mssmb2.SMBApiException

internal actual fun Throwable.shareError(): ShareError? = when ((this as? SMBApiException)?.status) {
    null -> null
    NtStatus.STATUS_OBJECT_NAME_NOT_FOUND -> ShareError.NAME_NOT_FOUND
    NtStatus.STATUS_OBJECT_PATH_NOT_FOUND -> ShareError.PATH_NOT_FOUND
    NtStatus.STATUS_NO_SUCH_FILE -> ShareError.NO_SUCH_FILE
    else -> ShareError.OTHER
}
