import UIKit
import Shared
import TossPayments

/// The shared coordinator owns the reservation, server approval and recovery.
/// This native presenter only obtains the SDK authorization result.
final class IosTossPresenter: NSObject, TossPaymentPresenter {
    weak var host: UIViewController?
    private weak var active: IosTossWidgetController?

    func present(request: TossWidgetRequest, callback: TossWidgetCallback) {
        DispatchQueue.main.async { [weak self] in
            guard let self = self, let host = self.host,
                  host.viewIfLoaded?.window != nil,
                  host.presentedViewController == nil, self.active == nil else {
                callback.onUnknown()
                return
            }
            guard request.clientKey.hasPrefix("test_gck_"),
                  request.customerKey.range(of: "^[A-Za-z0-9_=.@-]{22,255}$", options: .regularExpression) != nil,
                  request.orderId.range(of: "^[A-Za-z0-9_=-]{10,64}$", options: .regularExpression) != nil,
                  !request.orderName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
                  request.amount > 0,
                  request.expiresAtEpochMillis > Int64(Date().timeIntervalSince1970 * 1000) else {
                callback.onFailed()
                return
            }

            let controller = IosTossWidgetController(request: request, callback: callback)
            controller.modalPresentationStyle = .fullScreen
            controller.isModalInPresentation = true
            self.active = controller
            host.present(controller, animated: true)
        }
    }
}

/// Separate delegates distinguish method/terms readiness without relying on SDK view-name strings.
private final class WidgetStatus: NSObject, TossPaymentsWidgetStatusDelegate {
    var onLoad: (() -> Void)?
    var onFail: ((String) -> Void)?

    func didReceivedLoad(_ name: String) {
        DispatchQueue.main.async { [weak self] in self?.onLoad?() }
    }

    func didReceiveFail(_ fail: TossPaymentsResult.Fail) {
        let code = (fail.errorCode as String?) ?? ""
        DispatchQueue.main.async { [weak self] in self?.onFail?(code) }
    }
}

private final class IosTossWidgetController: UIViewController, TossPaymentsDelegate {
    private enum Outcome {
        case authorized(String, String, Int32)
        case cancelled
        case failed
        case unknown
    }

    private let request: TossWidgetRequest
    private let callback: TossWidgetCallback
    private let widget: PaymentWidget
    private let methodStatus = WidgetStatus()
    private let agreementStatus = WidgetStatus()
    private let payButton = UIButton(type: .system)
    private let notice = UILabel()
    private let body = UIStackView()
    private var methodsReady = false
    private var agreementReady = false
    private var started = false
    private var completed = false
    private var statusCheckAvailable = false
    private var statusCheck: DispatchWorkItem?
    private var loadTimeout: DispatchWorkItem?

    private let walnut = UIColor(red: 0.28, green: 0.23, blue: 0.19, alpha: 1)
    private let ivory = UIColor(red: 0.99, green: 0.98, blue: 0.965, alpha: 1)
    private let rule = UIColor(red: 0.89, green: 0.865, blue: 0.83, alpha: 1)
    private let muted = UIColor(red: 0.44, green: 0.41, blue: 0.37, alpha: 1)
    private var amountText: String {
        let formatter = NumberFormatter()
        formatter.numberStyle = .decimal
        formatter.locale = Locale(identifier: "ko_KR")
        return (formatter.string(from: NSNumber(value: request.amount)) ?? String(request.amount)) + "원"
    }

    init(request: TossWidgetRequest, callback: TossWidgetCallback) {
        self.request = request
        self.callback = callback
        self.widget = PaymentWidget(clientKey: request.clientKey, customerKey: request.customerKey)
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) { fatalError("Use init(request:callback:)") }

    override func viewDidLoad() {
        super.viewDidLoad()
        overrideUserInterfaceStyle = .light
        view.backgroundColor = ivory
        buildLayout()

        widget.delegate = self
        methodStatus.onLoad = { [weak self] in
            self?.methodsReady = true
            self?.refreshLoadingState()
        }
        agreementStatus.onLoad = { [weak self] in
            self?.agreementReady = true
            self?.refreshLoadingState()
        }
        methodStatus.onFail = { [weak self] code in self?.handleWidgetFailure(code) }
        agreementStatus.onFail = { [weak self] code in self?.handleWidgetFailure(code) }

        let methods = widget.renderPaymentMethods(amount: PaymentMethodWidget.Amount(value: .init(request.amount)))
        methods.widgetStatusDelegate = methodStatus
        let agreement = widget.renderAgreement()
        agreement.widgetStatusDelegate = agreementStatus

        // Let the SDK provide its natural view heights, just as its UIKit sample does.
        // The spacer places terms directly above the fixed footer when everything fits.
        let spacer = UIView()
        spacer.setContentHuggingPriority(.init(1), for: .vertical)
        spacer.setContentCompressionResistancePriority(.init(1), for: .vertical)
        methods.setContentHuggingPriority(.required, for: .vertical)
        agreement.setContentHuggingPriority(.required, for: .vertical)
        methods.setContentCompressionResistancePriority(.required, for: .vertical)
        agreement.setContentCompressionResistancePriority(.required, for: .vertical)
        body.addArrangedSubview(methods)
        body.addArrangedSubview(spacer)
        body.addArrangedSubview(agreement)

        NotificationCenter.default.addObserver(self, selector: #selector(appBecameActive),
            name: UIApplication.didBecomeActiveNotification, object: nil)
        showNotice("결제수단 불러오는 중…")
        updateButton()

        let timeout = DispatchWorkItem { [weak self] in
            guard let self = self, !self.completed, !self.methodsReady || !self.agreementReady else { return }
            self.showNotice("결제수단을 불러오지 못했어요. 연결을 확인하고 다시 시도해 주세요.")
        }
        loadTimeout = timeout
        DispatchQueue.main.asyncAfter(deadline: .now() + 20, execute: timeout)
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        if completed {
            presentingViewController?.dismiss(animated: true)
        } else if started {
            offerStatusCheck()
        }
    }

    override func viewDidDisappear(_ animated: Bool) {
        super.viewDidDisappear(animated)
        // A provider sheet or app-to-app handoff is NOT evidence of cancellation.
        if isBeingDismissed && !completed { finish(started ? .unknown : .cancelled) }
    }

    deinit {
        NotificationCenter.default.removeObserver(self)
        statusCheck?.cancel()
        loadTimeout?.cancel()
    }

    private func buildLayout() {
        let header = UIStackView()
        header.axis = .horizontal
        header.alignment = .center
        header.spacing = 12
        let close = UIButton(type: .system)
        close.setImage(UIImage(systemName: "chevron.left"), for: .normal)
        close.tintColor = walnut
        close.accessibilityLabel = "뒤로가기"
        close.addTarget(self, action: #selector(closeTapped), for: .touchUpInside)
        close.widthAnchor.constraint(equalToConstant: 44).isActive = true
        close.heightAnchor.constraint(equalToConstant: 44).isActive = true
        let title = UILabel()
        title.text = "결제수단 선택"
        title.font = .preferredFont(forTextStyle: .headline)
        title.textColor = walnut
        header.addArrangedSubview(close)
        header.addArrangedSubview(title)
        header.addArrangedSubview(UIView())

        let amountRow = UIStackView()
        amountRow.axis = .horizontal
        amountRow.alignment = .center
        amountRow.isLayoutMarginsRelativeArrangement = true
        amountRow.layoutMargins = UIEdgeInsets(top: 12, left: 18, bottom: 12, right: 18)
        let amountLabel = UILabel()
        amountLabel.text = "결제 금액"
        amountLabel.textColor = muted
        amountLabel.font = .preferredFont(forTextStyle: .subheadline)
        let amount = UILabel()
        amount.text = amountText
        amount.textAlignment = .right
        amount.textColor = walnut
        amount.font = .systemFont(ofSize: 22, weight: .bold)
        amountRow.addArrangedSubview(amountLabel)
        amountRow.addArrangedSubview(amount)

        let divider = UIView()
        divider.backgroundColor = rule
        divider.heightAnchor.constraint(equalToConstant: 1 / UIScreen.main.scale).isActive = true

        let scroll = UIScrollView()
        scroll.backgroundColor = .white
        scroll.alwaysBounceVertical = false
        body.axis = .vertical
        body.alignment = .fill
        body.spacing = 0
        body.translatesAutoresizingMaskIntoConstraints = false
        scroll.addSubview(body)
        NSLayoutConstraint.activate([
            body.topAnchor.constraint(equalTo: scroll.contentLayoutGuide.topAnchor),
            body.bottomAnchor.constraint(equalTo: scroll.contentLayoutGuide.bottomAnchor),
            body.leadingAnchor.constraint(equalTo: scroll.contentLayoutGuide.leadingAnchor),
            body.trailingAnchor.constraint(equalTo: scroll.contentLayoutGuide.trailingAnchor),
            body.widthAnchor.constraint(equalTo: scroll.frameLayoutGuide.widthAnchor),
            body.heightAnchor.constraint(greaterThanOrEqualTo: scroll.frameLayoutGuide.heightAnchor)
        ])

        let footer = UIStackView()
        footer.axis = .vertical
        footer.spacing = 4
        footer.isLayoutMarginsRelativeArrangement = true
        footer.layoutMargins = UIEdgeInsets(top: 4, left: 16, bottom: 4, right: 16)
        notice.numberOfLines = 0
        notice.font = .preferredFont(forTextStyle: .footnote)
        notice.textColor = muted
        notice.textAlignment = .center
        payButton.setTitle("\(amountText) 결제하기", for: .normal)
        payButton.setTitleColor(.white, for: .normal)
        payButton.setTitleColor(.white, for: .disabled)
        payButton.titleLabel?.font = .systemFont(ofSize: 15, weight: .semibold)
        payButton.layer.cornerRadius = 10
        payButton.heightAnchor.constraint(greaterThanOrEqualToConstant: 48).isActive = true
        payButton.addTarget(self, action: #selector(payTapped), for: .touchUpInside)
        footer.addArrangedSubview(notice)
        footer.addArrangedSubview(payButton)
        footer.setContentHuggingPriority(.required, for: .vertical)

        let layout = UIStackView(arrangedSubviews: [header, divider, amountRow, scroll, footer])
        layout.axis = .vertical
        layout.alignment = .fill
        layout.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(layout)
        let safe = view.safeAreaLayoutGuide
        NSLayoutConstraint.activate([
            layout.topAnchor.constraint(equalTo: safe.topAnchor),
            layout.leadingAnchor.constraint(equalTo: safe.leadingAnchor),
            layout.trailingAnchor.constraint(equalTo: safe.trailingAnchor),
            layout.bottomAnchor.constraint(equalTo: safe.bottomAnchor),
            scroll.heightAnchor.constraint(greaterThanOrEqualToConstant: 0)
        ])
        scroll.setContentHuggingPriority(.defaultLow, for: .vertical)
        scroll.setContentCompressionResistancePriority(.defaultLow, for: .vertical)
    }

    private func refreshLoadingState() {
        guard !completed else { return }
        if methodsReady && agreementReady && !started {
            loadTimeout?.cancel()
            showNotice(nil)
        }
        updateButton()
    }

    private func showNotice(_ message: String?) {
        notice.text = message
        notice.isHidden = message == nil
    }

    private func updateButton() {
        let checking = started && statusCheckAvailable
        payButton.setTitle(checking ? "결제 상태 확인" : "\(amountText) 결제하기", for: .normal)
        payButton.isEnabled = !completed && (started ? statusCheckAvailable : (methodsReady && agreementReady))
        payButton.backgroundColor = payButton.isEnabled ? walnut : rule
    }

    @objc private func closeTapped() {
        if completed {
            presentingViewController?.dismiss(animated: true)
        } else {
            finish(started ? .unknown : .cancelled)
        }
    }

    @objc private func appBecameActive() {
        if started { offerStatusCheck() }
    }

    @objc private func payTapped() {
        guard !completed else { return }
        if started {
            if statusCheckAvailable { finish(.unknown) }
            return
        }
        guard methodsReady && agreementReady else { return }
        guard Int64(Date().timeIntervalSince1970 * 1000) < request.expiresAtEpochMillis else {
            finish(.cancelled)
            return
        }

        started = true
        statusCheckAvailable = false
        showNotice("결제창 연결 중…")
        updateButton()
        let check = DispatchWorkItem { [weak self] in self?.offerStatusCheck() }
        statusCheck = check
        DispatchQueue.main.asyncAfter(deadline: .now() + 8, execute: check)

        widget.requestPayment(
            info: DefaultWidgetPaymentInfo(
                orderId: request.orderId,
                orderName: request.orderName,
                appScheme: "sisocoffee-payment://"
            ),
            on: self
        )
    }

    private func offerStatusCheck() {
        guard started, !completed else { return }
        statusCheckAvailable = true
        showNotice("결제창에서 돌아왔거나 열리지 않았다면 상태를 확인해 주세요.")
        updateButton()
    }

    private func handleWidgetFailure(_ code: String) {
        guard !completed else { return }
        if ["NEED_CARD_PAYMENT_DETAIL", "NEED_REFUND_ACCOUNT_DETAIL", "NOT_AGREED_TERMS"].contains(code) {
            started = false
            statusCheckAvailable = false
            statusCheck?.cancel()
            showNotice("결제수단과 필수 이용약관을 확인해 주세요.")
            updateButton()
        } else {
            finish(started ? .unknown : .failed)
        }
    }

    func handleSuccessResult(_ success: TossPaymentsResult.Success) {
        DispatchQueue.main.async { [weak self] in
            guard let self = self, self.started, !self.completed else { return }
            let id = (success.orderId as String?) ?? ""
            let key = (success.paymentKey as String?) ?? ""
            // The SDK may represent the amount as an integer or floating-point number.
            // Reject fractions, out-of-range values and mismatched callbacks in either case.
            let rawAmount = success.amount
            let numericValue = (rawAmount as? NSNumber)?.doubleValue
                ?? Double((rawAmount as? String) ?? "")
            guard let value = numericValue,
                  let amount = Int32(exactly: value),
                  amount == self.request.amount,
                  id == self.request.orderId, !key.isEmpty else {
                self.finish(.unknown)
                return
            }
            self.finish(.authorized(id, key, amount))
        }
    }

    func handleFailResult(_ fail: TossPaymentsResult.Fail) {
        DispatchQueue.main.async { [weak self] in
            guard let self = self, !self.completed else { return }
            let code = (fail.errorCode as String?) ?? ""
            switch code {
            case "NEED_CARD_PAYMENT_DETAIL", "NEED_REFUND_ACCOUNT_DETAIL", "NOT_AGREED_TERMS":
                self.handleWidgetFailure(code)
            case "PAY_PROCESS_CANCELED":
                self.finish(.cancelled)
            case "PAY_PROCESS_ABORTED", "REJECT_CARD_COMPANY":
                self.finish(.failed)
            default:
                // A transport/SDK failure after handoff might have lost authorization.
                self.finish(self.started ? .unknown : .failed)
            }
        }
    }

    private func finish(_ outcome: Outcome) {
        guard !completed else { return }
        completed = true
        statusCheck?.cancel()
        loadTimeout?.cancel()
        updateButton()

        // Deliver exactly once, before dismissal; authorization is still not server approval.
        switch outcome {
        case let .authorized(orderId, paymentKey, amount):
            callback.onAuthorized(orderId: orderId, paymentKey: paymentKey, amount: amount)
        case .cancelled: callback.onCancelled()
        case .failed: callback.onFailed()
        case .unknown: callback.onUnknown()
        }

        if let parent = presentingViewController {
            parent.dismiss(animated: true)
        }
    }
}
