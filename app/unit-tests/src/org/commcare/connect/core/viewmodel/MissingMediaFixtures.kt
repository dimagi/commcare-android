package org.commcare.connect.core.viewmodel

import io.mockk.mockk
import org.commcare.resources.model.MissingMediaException
import org.javarosa.core.util.SizeBoundUniqueVector

/** A media check result with one missing file. */
internal fun missingMedia() =
    SizeBoundUniqueVector<MissingMediaException>(1).apply {
        add(MissingMediaException(mockk(relaxed = true), "missing", MissingMediaException.MissingMediaExceptionType.FILE_NOT_FOUND))
    }
