/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.data

/** History exclusions omit future rows only; they never delete entries already stored in SQLite. */
internal fun shouldSaveNotificationHistoryEntry(
    sourcePackage: String,
    islandPackage: String,
    excludedPackages: Set<String>
): Boolean = sourcePackage.isNotBlank() && sourcePackage != islandPackage && sourcePackage !in excludedPackages
