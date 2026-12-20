# iosApp

Точка входа под iOS. Xcode-проект создаётся **на macOS** (здесь, на Linux, iOS не собирается).

Как подключить (на Mac):
1. `cd aichat-kmp && ./gradlew :shared:embedAndSignAppleFrameworkForXcode` — Gradle собирает framework `shared`.
2. В Xcode создать «iOS App» (SwiftUI) в этой папке `iosApp/`.
3. В Build Phases → Add Run Script:
   ```
   export RUBY_USER_DIRECTORY="$PROJECT_DIR/vendor/ruby"
   ./../gradlew embedAndSignAppleFrameworkForXcode
   ```
   (путь к gradlew — от корня проекта).
4. В `FRAMEWORK_SEARCH_PATHS` добавить:
   `$(SRCROOT)/../shared/build/xcode-frameworks/$(CONFIGURATION)/$(SDK_NAME)`
5. В `OTHER_LDFLAGS`: `-framework shared -ObjC`.
6. В SwiftUI-представлении обернуть общий контроллер:
   ```swift
   import shared
   struct ComposeRoot: UIViewControllerRepresentable {
       func makeUIViewController(context: Context) -> UIViewController {
           MainViewControllerKt.MainViewController()
       }
       func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
   }
   ```

Общий UI (`App()`) и `MainViewController()` уже в `shared/src/iosMain`.
