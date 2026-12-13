import XCTest

/// Captures the App Store screenshots against the live API.
/// Run through `ios/scripts/screenshots.sh`, which picks the simulator,
/// sets its location and status bar and passes SCREENSHOT_DIR.
@MainActor
final class ScreenshotTests: XCTestCase {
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
        // Skip the welcome presentation (UserDefaults argument domain).
        app.launchArguments += ["-onboardingSeenVersion", "99", "-whatsNewSeenVersion", "99"]
    }

    func testScreenshots() throws {
        app.launch()
        allowLocationIfAsked()

        // 1. List of nearby stations. The app opens on the map; the list is
        // where results can be awaited reliably, so it goes first.
        let listButton = app.buttons["Elenco"]
        XCTAssertTrue(listButton.waitForExistence(timeout: 10))
        listButton.tap()
        // Station rows are NavigationLinks whose label ends with the distance.
        let firstRow = app.buttons.matching(NSPredicate(format: "label CONTAINS ' km'")).firstMatch
        XCTAssertTrue(firstRow.waitForExistence(timeout: 30), "No results loaded")
        sleep(1)
        snap("01-elenco")

        // 2. Map
        app.buttons["Mappa"].tap()
        sleep(8)  // let tiles load (4 s was sometimes not enough)
        snap("02-mappa")
        app.buttons["Elenco"].tap()

        // 3. Station detail
        XCTAssertTrue(firstRow.waitForExistence(timeout: 10))
        firstRow.tap()
        XCTAssertTrue(app.navigationBars.buttons["Qui attorno"].waitForExistence(timeout: 5)
                      || app.navigationBars.buttons.element(boundBy: 0).waitForExistence(timeout: 1))
        sleep(3)
        snap("03-dettaglio")

        // 4. Price history of the same station, last month
        let history = app.staticTexts["Andamento prezzi"]
        for _ in 0..<8 where !(history.exists && history.isHittable) { app.swipeUp() }
        XCTAssertTrue(history.isHittable)
        app.buttons["Mese"].firstMatch.tap()
        sleep(3)
        // bring the chart up from below the fold, until the link under it shows
        let list = app.collectionViews.firstMatch
        let dayByDay = app.buttons["Prezzi giorno per giorno"]
        for _ in 0..<4 where !(dayByDay.exists && dayByDay.isHittable) { list.swipeUp(velocity: .slow) }
        sleep(2)
        snap("04-andamento")
        app.navigationBars.buttons.element(boundBy: 0).tap()
        XCTAssertTrue(app.navigationBars.buttons["Filtri"].waitForExistence(timeout: 5))

        // 5. Filters sheet
        app.navigationBars.buttons["Filtri"].tap()
        XCTAssertTrue(app.navigationBars["Filtri"].waitForExistence(timeout: 5))
        sleep(1)
        snap("05-filtri")
        app.navigationBars["Filtri"].buttons["Fine"].tap()

        // 6. EV charging stations on the map, nearest highlighted
        app.buttons["Mappa"].tap()
        let fuelButton = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Carburante'")).firstMatch
        XCTAssertTrue(fuelButton.waitForExistence(timeout: 5))
        fuelButton.tap()
        let electric = app.buttons["Elettrico"].firstMatch
        XCTAssertTrue(electric.waitForExistence(timeout: 5))
        electric.tap()
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH 'Il più vicino'")).firstMatch
                      .waitForExistence(timeout: 30), "No charging stations loaded")
        sleep(8)  // let tiles load
        snap("06-elettrico")
    }

    private func allowLocationIfAsked() {
        let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        let alert = springboard.alerts.firstMatch
        guard alert.waitForExistence(timeout: 5) else { return }
        // "Allow While Using App", whatever the simulator language.
        let allow = alert.buttons.matching(NSPredicate(
            format: "label CONTAINS[c] 'while' OR label CONTAINS[c] 'mentre' OR label CONTAINS[c] 'uso'"
        )).firstMatch
        (allow.exists ? allow : alert.buttons.element(boundBy: 1)).tap()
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
