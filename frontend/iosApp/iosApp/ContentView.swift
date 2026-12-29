import UIKit
import SwiftUI
import Shared

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Self.Context) -> UIViewController {
        let presenter = IosTossPresenter()
        let controller = MainViewControllerKt.MainViewController(
            paymentPresenter: presenter,
            paymentStore: IosPaymentKeychain()
        )
        presenter.host = controller
        return controller
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Self.Context) {}
}

struct ContentView: View {
    var body: some View {
        ComposeView()
            .ignoresSafeArea()
    }
}
