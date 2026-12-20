package com.in40.aichat.kmp.shared.settings

import kotlinx.cinterop.memScoped
import platform.CoreFoundation.CFBridgingRelease
import platform.CoreFoundation.CFDictionary
import platform.CoreFoundation.CFTypeRefVar
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

private const val SERVICE = "com.in40.aichat.kmp.settings"

private fun String.toNSData(): NSData? =
    NSString.create(string = this).dataUsingEncoding(NSUTF8StringEncoding)

private fun NSData.toUtf8String(): String? =
    NSString.create(data = this, encoding = NSUTF8StringEncoding) as? String

private class IosKeychainStore : SettingsStore {
    private fun baseQuery(key: String): Map<Any?, Any?> = mapOf(
        kSecClass to kSecClassGenericPassword,
        kSecAttrService to SERVICE,
        kSecAttrAccount to key,
    )

    override fun getString(key: String): String? = memScoped {
        val query = baseQuery(key) + mapOf(
            kSecReturnData to true,
            kSecMatchLimit to kSecMatchLimitOne,
        )
        val out = alloc<CFTypeRefVar>()
        val status = SecItemCopyMatching(query as CFDictionary, out.ptr)
        if (status != errSecSuccess) return@memScoped null
        (CFBridgingRelease(out.value) as? NSData)?.toUtf8String()
    }

    override fun putString(key: String, value: String?) {
        if (value == null) {
            SecItemDelete(baseQuery(key) as CFDictionary)
            return
        }
        val data = value.toNSData() ?: return
        val exists = SecItemCopyMatching(baseQuery(key) as CFDictionary, null) == errSecSuccess
        if (exists) {
            val update = mapOf<Any?, Any?>(kSecValueData to data)
            SecItemUpdate(baseQuery(key) as CFDictionary, update as CFDictionary)
        } else {
            val attrs = baseQuery(key) + mapOf(kSecValueData to data)
            SecItemAdd(attrs as CFDictionary, null)
        }
    }
}

actual fun platformSettingsStore(): SettingsStore = IosKeychainStore()
