import XCTest

/// Captures the Apple Watch App Store screenshots against the live API.
/// Run through `ios/scripts/screenshots.sh watch`.
@MainActor
final class WatchScreenshotTests: XCTestCase {
    private var app: XCUIApplication!
    private var outputDir: URL?

    override func setUpWithError() throws {
        continueAfterFailure = false
        if let dir = ProcessInfo.processInfo.environment["SCREENSHOT_DIR"] {
            outputDir = URL(fileURLWithPath: dir, isDirectory: true)
            try FileManager.default.createDirectory(at: outputDir!, withIntermediateDirectories: true)
        }
        app = XCUIApplication()
        app.launchArguments += ["-AppleLanguages", "(it)", "-AppleLocale", "it_IT"]
    }

    func testScreenshots() throws {
        app.launch()
        allowLocationIfAsked()

        // 1. The cheapest station, the first page
        XCTAssertTrue(app.buttons["Dettagli e prezzi"].waitForExistence(timeout: 30), "No results loaded")
        sleep(1)
        snap("01-economico")

        // 2. The other stations, one Digital Crown page down
        app.swipeUp()
        let firstRow = app.buttons.matching(NSPredicate(format: "label CONTAINS ' km'")).firstMatch
        XCTAssertTrue(firstRow.waitForExistence(timeout: 10))
        sleep(1)
        snap("02-elenco")

        // 3. Station detail (prices)
        firstRow.tap()
        XCTAssertTrue(app.buttons["Portami qui"].waitForExistence(timeout: 10)
                      || app.staticTexts["Self"].waitForExistence(timeout: 5))
        sleep(2)
        snap("03-dettaglio")

        // 4. Map + "Portami qui"
        // Slow drag, held at the end so the list doesn't coast past the map.
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.8)).press(
            forDuration: 0.1,
            thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.3)),
            withVelocity: .slow,
            thenHoldForDuration: 0.5)
        sleep(3)
        snap("04-mappa")
    }

    private func allowLocationIfAsked() {
        let allowed = NSPredicate(format:
            "label CONTAINS[c] 'while' OR label CONTAINS[c] 'mentre' OR label CONTAINS[c] 'uso'")
        // The permission prompt may belong to the app or to the system UI.
        for target in [app!, XCUIApplication(bundleIdentifier: "com.apple.Carousel")] {
            let button = target.buttons.matching(allowed).firstMatch
            if button.waitForExistence(timeout: 4) {
                button.tap()
                return
            }
        }
    }

    private func snap(_ name: String) {
        let shot = XCUIScreen.main.screenshot()
        let attachment = XCTAttachment(screenshot: shot)
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
        if let outputDir {
            try? shot.pngRepresentation.write(to: outputDir.appendingPathComponent("\(name).png"))
        }
    }
}
