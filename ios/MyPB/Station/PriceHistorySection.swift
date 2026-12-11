import Charts
import MyPBKit
import SwiftUI

/// "Andamento prezzi" in the station detail: the daily price history of one
/// fuel (`/gestore/<id>/storico`), as step lines for self and servito, with
/// the period's statistics and a day-by-day list. On days without data the
/// last recorded price holds: the line goes on, dashed.
///
/// One fuel at a time: fuels sit far apart on a price scale (Benzina ~1.9,
/// GPL ~0.7), and a shared axis would flatten the cent-level changes that
/// matter. The chosen period lives only in memory (nothing is stored), so the
/// privacy answers don't change.
struct PriceHistorySection: View {
    let stationID: String

    @Environment(\.mypbClient) private var client
    @State private var choice: PeriodChoice = .year
    /// The period the shown (or loading) history belongs to; changing it reloads.
    @State private var period: HistoryPeriod = .year
    @State private var customFrom = Calendar.current.date(byAdding: .day, value: -30, to: .now) ?? .now
    @State private var customTo = Date.now
    @State private var history: PriceHistory?
    @State private var error: String?
    @State private var isLoading = false
    @State private var fuel: String?

    var body: some View {
        Section {
            Picker("Periodo", selection: $choice) {
                ForEach(PeriodChoice.allCases) { Text($0.title).tag($0) }
            }
            .pickerStyle(.segmented)
            .onChange(of: choice) { _, new in
                if let preset = new.period { period = preset }
            }

            if choice == .custom {
                customRangeRows
            }

            content
        } header: {
            Text("Andamento prezzi")
        } footer: {
            if history?.series.isEmpty == false {
                Text("Prezzi rilevati da MIMIT alle 8 di ogni giorno.")
            }
        }
        .task(id: period) { await load() }
    }

    // MARK: - Period

    @ViewBuilder private var customRangeRows: some View {
        let range = HistoryPeriod.customRange()
        DatePicker("Dal", selection: $customFrom, in: range, displayedComponents: .date)
        DatePicker("Al", selection: $customTo, in: range, displayedComponents: .date)
        if customFrom > customTo {
            Label("La data iniziale deve precedere quella finale.", systemImage: "exclamationmark.triangle")
                .foregroundStyle(.secondary)
        }
        Button("Mostra") {
            period = .custom(from: customFrom, to: customTo)
        }
        .disabled(customFrom > customTo)
    }

    // MARK: - Content

    @ViewBuilder private var content: some View {
        if let history, !history.series.isEmpty {
            let fuels = history.fuels
            let selectedFuel = fuel.flatMap { fuels.contains($0) ? $0 : nil } ?? fuels[0]
            let series = history.series(fuel: selectedFuel)

            if fuels.count > 1 {
                Picker("Carburante", selection: Binding(get: { selectedFuel }, set: { fuel = $0 })) {
                    ForEach(fuels, id: \.self) { Text($0).tag($0) }
                }
            }

            Group {
                if series.contains(where: { $0.stats.isPartial }) {
                    let days = series.map(\.stats.daysWithData).max() ?? 0
                    let total = series.first?.stats.totalDays ?? 0
                    let uncovered = series.contains { $0.hasUncoveredDays }
                    Text("Dati parziali: \(days) \(days == 1 ? "giorno" : "giorni") su \(total) con un prezzo registrato. Negli altri vale l'ultimo prezzo registrato (linea tratteggiata)\(uncovered ? "; prima del primo prezzo registrato non ci sono dati." : ".")")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }

                PriceHistoryChart(series: series, fuel: selectedFuel, from: history.from, to: history.to)
                    .frame(height: 240)
                    .padding(.vertical, 8)

                ForEach(series) { PriceStatsRow(series: $0, fuel: selectedFuel) }

                NavigationLink("Prezzi giorno per giorno") {
                    DailyPricesView(series: series, fuel: selectedFuel)
                }
            }
            // a new period keeps the previous one on screen, dimmed, while it loads
            .opacity(isLoading ? 0.45 : 1)
        } else if let history {
            Label(
                history.isPeriodWithoutData
                    ? "Per questo periodo i prezzi MIMIT non sono ancora disponibili: l'archivio storico viene pubblicato a fine trimestre."
                    : "Nessun prezzo registrato per questo impianto nel periodo scelto.",
                systemImage: "chart.line.downtrend.xyaxis"
            )
            .foregroundStyle(.secondary)
        } else if let error {
            VStack(alignment: .leading, spacing: 8) {
                Label(error, systemImage: "exclamationmark.triangle")
                    .foregroundStyle(.secondary)
                Button("Riprova") { Task { await load() } }
                    .buttonStyle(.glass)
            }
        } else {
            ProgressView()
                .frame(maxWidth: .infinity)
        }
    }

    private func load() async {
        isLoading = true
        defer { isLoading = false }
        do {
            let loaded = try await client.priceHistory(id: stationID, period: period)
            history = loaded
            error = nil
        } catch {
            // a newer period cancelled this request: its own load reports
            if Task.isCancelled { return }
            history = nil
            self.error = if case .server(503) = error {
                "Storico prezzi non disponibile, riprova più tardi."
            } else {
                error.localizedDescription
            }
        }
    }
}

enum PeriodChoice: String, CaseIterable, Identifiable {
    case week, month, year, custom

    var id: Self { self }

    var title: String {
        switch self {
        case .week: "Settimana"
        case .month: "Mese"
        case .year: "Anno"
        case .custom: "Intervallo"
        }
    }

    /// The preset period; nil for a custom range, loaded on "Mostra".
    var period: HistoryPeriod? {
        switch self {
        case .week: .week
        case .month: .month
        case .year: .year
        case .custom: nil
        }
    }
}

// MARK: - Colors

extension PriceSeries {
    /// Fixed per entity, never per position: self is slot 1 (blue), servito
    /// slot 2 (orange) of the validated categorical palette, with their own
    /// light and dark steps (same values as the web app).
    var chartColor: Color { isSelfService ? .historySelf : .historyServito }
}

extension Color {
    static let historySelf = Color(light: 0x257DE0, dark: 0x338CED)
    static let historyServito = Color(light: 0xF47230, dark: 0xE76624)

    init(light: UInt32, dark: UInt32) {
        self.init(uiColor: UIColor { traits in
            let rgb = traits.userInterfaceStyle == .dark ? dark : light
            return UIColor(
                red: CGFloat((rgb >> 16) & 0xFF) / 255,
                green: CGFloat((rgb >> 8) & 0xFF) / 255,
                blue: CGFloat(rgb & 0xFF) / 255,
                alpha: 1)
        })
    }
}

// MARK: - Chart

private struct PriceHistoryChart: View {
    let series: [PriceSeries]
    let fuel: String
    /// First and last day of the period: the x axis spans it whatever the data.
    let from: Date
    let to: Date

    @State private var selectedDay: Date?

    var body: some View {
        Chart {
            // self drawn last, on top: where both prices are equal the lines
            // coincide, and self is the price most drivers pay
            ForEach(series.reversed()) { s in
                // one line per run: recorded prices solid, carried ones dashed
                ForEach(Array(s.lineRuns.enumerated()), id: \.offset) { index, run in
                    ForEach(run.points) { point in
                        LineMark(
                            x: .value("Giorno", point.day, unit: .day),
                            y: .value("Prezzo", point.price ?? 0),
                            series: .value("Tratto", "\(s.id)#\(index)")
                        )
                        .foregroundStyle(by: .value("Tipo", s.serviceName))
                        // the day's price holds until the next change
                        .interpolationMethod(.stepEnd)
                        .lineStyle(StrokeStyle(
                            lineWidth: 2, lineCap: run.isCarried ? .butt : .round, lineJoin: .round,
                            dash: run.isCarried ? [4, 4] : []))
                    }
                }
                ForEach(Array(s.segments.enumerated()), id: \.offset) { _, segment in
                    if segment.count == 1, let point = segment.first {
                        // a lone day has no line to show it
                        PointMark(x: .value("Giorno", point.day, unit: .day), y: .value("Prezzo", point.price ?? 0))
                            .foregroundStyle(by: .value("Tipo", s.serviceName))
                            .symbolSize(40)
                    }
                }
                if let last = s.lastPriced {
                    PointMark(x: .value("Giorno", last.day, unit: .day), y: .value("Prezzo", last.price ?? 0))
                        .foregroundStyle(by: .value("Tipo", s.serviceName))
                        .symbolSize(40)
                        // above the dot and kept inside the plot: the last day is often at
                        // the right edge, where a trailing label would run into the axis
                        .annotation(position: .top, spacing: 4,
                                    overflowResolution: .init(x: .fit(to: .plot), y: .fit(to: .plot))) {
                            if endLabelsFit {
                                Text(MyPBFormat.priceValue(last.price))
                                    .font(.caption2.weight(.semibold))
                                    .monospacedDigit()
                                    .foregroundStyle(.primary)
                            }
                        }
                }
            }

            if let selected = selectedPoint {
                RuleMark(x: .value("Giorno", selected, unit: .day))
                    .foregroundStyle(Color.secondary.opacity(0.4))
                    .lineStyle(StrokeStyle(lineWidth: 1))
                    .annotation(position: .top, spacing: 4, overflowResolution: .init(x: .fit(to: .chart), y: .disabled)) {
                        SelectionCallout(day: selected, series: series, fuel: fuel)
                    }
            }
        }
        // color by entity through a fixed scale: per-mark constant styles are
        // not reliably kept apart between series by Swift Charts
        .chartForegroundStyleScale(domain: ["Self", "Servito"], range: [Color.historySelf, Color.historyServito])
        .chartXSelection(value: $selectedDay)
        .chartXScale(domain: from...(Calendar.current.date(byAdding: .day, value: 1, to: to) ?? to))
        .chartYScale(domain: .automatic(includesZero: false))
        .chartYAxisLabel(MyPBFormat.unit(forFuel: fuel))
        .chartXAxis {
            AxisMarks(values: .automatic(desiredCount: 4)) { _ in
                AxisGridLine()
                AxisValueLabel(format: .dateTime.day().month(.abbreviated).locale(Locale(identifier: "it_IT")))
            }
        }
        .chartLegend(.hidden)
        .safeAreaInset(edge: .top, spacing: 8) {
            if series.count > 1 { legend }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(accessibilitySummary)
    }

    /// Legend with line keys; a single series needs none (the stats row names it).
    private var legend: some View {
        HStack(spacing: 16) {
            ForEach(series) { s in
                HStack(spacing: 6) {
                    Capsule().fill(s.chartColor).frame(width: 14, height: 2)
                    Text(s.serviceName).font(.caption).foregroundStyle(.secondary)
                }
            }
            Spacer()
        }
    }

    /// End labels only when the two last prices are far enough apart not to
    /// collide; otherwise the legend, the callout and the stats carry them.
    private var endLabelsFit: Bool {
        let lasts = series.compactMap { $0.lastPriced?.price }
        guard lasts.count == 2, let low = lasts.min(), let high = lasts.max() else { return true }
        let all = series.flatMap { $0.points.compactMap(\.price) }
        guard let minP = all.min(), let maxP = all.max(), maxP > minP else { return false }
        return (high - low) / (maxP - minP) > 0.08
    }

    /// The day of the point nearest to the touch.
    private var selectedPoint: Date? {
        guard let selectedDay, let days = series.first?.points.map(\.day) else { return nil }
        return days.min { abs($0.timeIntervalSince(selectedDay)) < abs($1.timeIntervalSince(selectedDay)) }
    }

    private var accessibilitySummary: String {
        let parts = series.map { s in
            guard let first = s.stats.first, let last = s.stats.last else { return "\(s.serviceName): nessun dato" }
            return "\(s.serviceName) da \(MyPBFormat.price(first, fuel: fuel)) a \(MyPBFormat.price(last, fuel: fuel))"
        }
        return "Andamento del prezzo di \(fuel): " + parts.joined(separator: "; ")
            + ". I valori giorno per giorno sono nell'elenco sotto il grafico."
    }
}

/// Day and every series' price at the touched point; the value leads.
private struct SelectionCallout: View {
    let day: Date
    let series: [PriceSeries]
    let fuel: String

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(MyPBFormat.day(day))
                .font(.caption)
                .foregroundStyle(.secondary)
            ForEach(series) { s in
                HStack(spacing: 6) {
                    Capsule().fill(s.chartColor).frame(width: 12, height: 2)
                    Text(price(s)).font(.caption.weight(.semibold)).monospacedDigit()
                    Text(s.serviceName).font(.caption).foregroundStyle(.secondary)
                }
                if let carried = carriedFrom(s) {
                    Text("nessun dato: ultimo prezzo del \(MyPBFormat.shortDay(carried))")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .padding(8)
        // solid: a material inside a chart annotation renders black in light mode
        .background(Color(uiColor: .systemBackground), in: .rect(cornerRadius: 8))
        .overlay(RoundedRectangle(cornerRadius: 8).stroke(Color.secondary.opacity(0.3), lineWidth: 1))
    }

    private func price(_ s: PriceSeries) -> String {
        guard let point = s.points.first(where: { $0.day == day }), let value = point.price else {
            return "nessun dato"
        }
        return MyPBFormat.price(value, fuel: fuel)
    }

    /// The day a carried price was recorded; nil when recorded on this day.
    private func carriedFrom(_ s: PriceSeries) -> Date? {
        guard let point = s.points.first(where: { $0.day == day }), point.isCarried else { return nil }
        return point.priceDay
    }
}

// MARK: - Statistics

private struct PriceStatsRow: View {
    let series: PriceSeries
    let fuel: String

    var body: some View {
        let stats = series.stats
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                Capsule().fill(series.chartColor).frame(width: 14, height: 2)
                Text(series.serviceName).font(.headline)
            }
            Grid(alignment: .leading, horizontalSpacing: 16, verticalSpacing: 6) {
                GridRow {
                    stat("Minimo", MyPBFormat.price(stats.minimum, fuel: fuel), stats.minimumDay.map { "il " + MyPBFormat.shortDay($0) })
                    stat("Massimo", MyPBFormat.price(stats.maximum, fuel: fuel), stats.maximumDay.map { "il " + MyPBFormat.shortDay($0) })
                }
                GridRow {
                    stat("Media", MyPBFormat.price(stats.average, fuel: fuel), nil)
                    stat("Variazione", change, stats.changePercent.map(MyPBFormat.signedPercent))
                }
            }
        }
        .padding(.vertical, 4)
        .accessibilityElement(children: .combine)
    }

    private var change: String {
        guard let value = series.stats.change else { return "-" }
        if value == 0 { return "invariato" }
        return (value > 0 ? "▲ " : "▼ ") + MyPBFormat.signedPrice(value) + " " + MyPBFormat.unit(forFuel: fuel)
    }

    private func stat(_ label: String, _ value: String, _ detail: String?) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(label).font(.caption).foregroundStyle(.secondary)
            Text(value).font(.subheadline.weight(.medium)).monospacedDigit()
            if let detail {
                Text(detail).font(.caption2).foregroundStyle(.secondary)
            }
        }
    }
}

// MARK: - Day by day

/// Every day of the period, newest first: the values behind the chart.
private struct DailyPricesView: View {
    let series: [PriceSeries]
    let fuel: String

    var body: some View {
        let days = (series.first?.points.map(\.day) ?? []).reversed()
        List(Array(days), id: \.self) { day in
            HStack {
                Text(MyPBFormat.day(day))
                Spacer()
                ForEach(series) { s in
                    VStack(alignment: .trailing, spacing: 1) {
                        // a carried price is muted: nothing was recorded that day
                        Text(price(s, day)).monospacedDigit()
                            .foregroundStyle(isCarried(s, day) ? .secondary : .primary)
                            .italic(isCarried(s, day))
                        if series.count > 1 {
                            Text(s.serviceName).font(.caption2).foregroundStyle(.secondary)
                        }
                    }
                    .frame(minWidth: 70, alignment: .trailing)
                }
            }
            .accessibilityElement(children: .combine)
        }
        .navigationTitle("\(fuel), \(MyPBFormat.unit(forFuel: fuel))")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func price(_ s: PriceSeries, _ day: Date) -> String {
        s.points.first { $0.day == day }?.price.map { MyPBFormat.priceValue($0) } ?? "—"
    }

    private func isCarried(_ s: PriceSeries, _ day: Date) -> Bool {
        s.points.first { $0.day == day }?.isCarried ?? false
    }
}
