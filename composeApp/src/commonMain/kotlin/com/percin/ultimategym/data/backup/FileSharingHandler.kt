package com.percin.ultimategym.data.backup

expect class FileSharingHandler {
    suspend fun shareJsonFile(fileName: String, jsonContent: String, shareTitle: String)

    /** Opens the system file browser to choose a location. Returns false if the user cancels. */
    suspend fun saveJsonFile(fileName: String, jsonContent: String): Boolean

    suspend fun pickJsonFile(): String?
}