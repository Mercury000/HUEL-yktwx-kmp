import SwiftUI
import CaiXiaoTongShared

struct ComposeRootView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

@main
struct CaiXiaoTongApp: App {
    var body: some Scene {
        WindowGroup {
            ComposeRootView()
                .ignoresSafeArea(.all)
                .onOpenURL { url in
                    // Payment return schemes (e.g. yktwx://hellobike-pay/paysign/) bring the app back to foreground.
                    _ = url
                }
        }
    }
}
