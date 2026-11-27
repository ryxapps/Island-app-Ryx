package com.agupta07505.smartisland.util

/** Isolated FileProvider so history attachments do not collide with the debug-update provider. */
class NotificationHistoryFileProvider : androidx.core.content.FileProvider()
