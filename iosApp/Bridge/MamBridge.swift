// Swift-мост WorksPad MAM SDK → KMP (протокол TunnelProvider из фреймворка Shared).
import Foundation
import WorksPadMAMSDK

@objc(MamBridgeIos)
public class MamBridgeIos: NSObject, TunnelProvider, WorksPadMAMDelegate {
    private var proxyAddr: WorksPadMAMProxyServerAddress?
    private var login = "", pass = ""
    private static var strongDelegate: MamBridgeIos?   // SDK держит делегат слабо

    public func isAvailable() -> Bool { proxyAddr != nil }
    public func proxyHostPort() -> String? { proxyAddr.map { "\($0.host):\($0.port)" } }
    public func epaLogin() -> String { login }
    public func epaPassword() -> String { pass }

    public func authenticate(login: String, password: String, server: String,
                             clientId: String, cb: @escaping (String) -> Void) {
        self.login = login; self.pass = password
        MamBridgeIos.strongDelegate = self
        WorksPadMAM.shared.delegate = self
        // Передача учётных данных — через completion делегата (Manual 4.1.1).
        WorksPadMAM.shared.startSDK(mdmAppInstallationID: nil)
        cb("MAM iOS: startSDK вызван (сервер/ClientID задаются в конфигурации SDK)")
    }
    public func startProxy(cb: @escaping (String) -> Void) { cb("proxy: \(proxyAddr.map { "\($0.host):\($0.port)" } ?? "нет")") }
    public func stopProxy(cb: @escaping (String) -> Void) { cb("остановлен при уходе в background") }
    public func statusText() -> String { proxyAddr.map { "прокси \($0.host):\($0.port)" } ?? "прокси не поднят" }

    // WorksPadMAMDelegate
    public func worksPadMAM(proxyConnectionEstablishedSuccessfullyWith proxyAddress: WorksPadMAMProxyServerAddress) {
        proxyAddr = proxyAddress
    }
}
