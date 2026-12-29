import Foundation
import Security
import Shared

/// Account-scoped recovery metadata. Keep authorization data out of UserDefaults and backups.
final class IosPaymentKeychain: NSObject, IosPaymentStore {
    private func query(_ key: String) -> [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: "com.cafeorder.app.payment-recovery.v1",
            kSecAttrAccount as String: key
        ]
    }

    func readPaymentValue(key: String) -> IosPaymentReadResult {
        var request = query(key)
        request[kSecReturnData as String] = true
        request[kSecMatchLimit as String] = kSecMatchLimitOne
        var item: CFTypeRef?
        let status = SecItemCopyMatching(request as CFDictionary, &item)
        if status == errSecItemNotFound {
            return IosPaymentReadResult(success: true, value: nil)
        }
        guard status == errSecSuccess,
              let data = item as? Data,
              let value = String(data: data, encoding: .utf8) else {
            return IosPaymentReadResult(success: false, value: nil)
        }
        return IosPaymentReadResult(success: true, value: value)
    }

    func writePaymentValue(key: String, value: String) -> Bool {
        let request = query(key)
        let data = Data(value.utf8)
        let attributes: [String: Any] = [
            kSecValueData as String: data
        ]
        let status = SecItemUpdate(request as CFDictionary, attributes as CFDictionary)
        if status == errSecSuccess { return true }
        guard status == errSecItemNotFound else { return false }

        var item = request
        item[kSecValueData as String] = data
        item[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        let addStatus = SecItemAdd(item as CFDictionary, nil)
        if addStatus == errSecDuplicateItem {
            return SecItemUpdate(request as CFDictionary, attributes as CFDictionary) == errSecSuccess
        }
        return addStatus == errSecSuccess
    }
}
