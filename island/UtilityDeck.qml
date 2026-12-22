import QtQuick
import QtQuick.Controls
import QtQuick.Layouts

ColumnLayout {
    id: deck
    property int page: 1
    property var readings: ({})
    property var weather: ({})
    property var devices: []
    property var controller
    property color ink: "#86e7ca"
    signal navigate(int page)
    signal closeRequested()
    signal settingsRequested()
    readonly property var labels: ["Downloads", "Bandeja", "Copiados", "Clima", "Sol e Lua", "Ar", "Calendário", "Hardware", "Bluetooth"]
    readonly property var downloads: readings.downloads || ({items: []})
    readonly property var hardware: readings.hardware || ({})
    readonly property var current: weather.current || ({})
    readonly property var air: weather.air || ({})
    readonly property var privacy: readings.privacy || ({})
    property date today: new Date()
    property int month: today.getMonth()
    property int year: today.getFullYear()
    spacing: 9

    function number(value, unit, precision) {
        return value === null || value === undefined || !isFinite(Number(value))
             ? "—" : Number(value).toFixed(precision || 0) + (unit || "")
    }
    function bytes(value, speed) {
        if (value === undefined || value === null) return "—"
        let n = Number(value), units = ["B", "KB", "MB", "GB"], i = 0
        while (n >= 1024 && i < units.length - 1) { n /= 1024; i++ }
        return n.toFixed(i === 0 ? 0 : 1) + " " + units[i] + (speed ? "/s" : "")
    }
    function weatherName(code) {
        if (code === undefined || code === null) return "Sem dados"
        if (code === 0) return "Céu limpo"
        if (code <= 2) return "Parcialmente nublado"
        if (code === 3) return "Nublado"
        if (code <= 48) return "Nevoeiro"
        if (code <= 67) return "Chuva"
        if (code <= 77) return "Neve"
        if (code <= 82) return "Pancadas de chuva"
        if (code <= 86) return "Neve"
        return "Trovoadas"
    }
    function weatherIcon(code, day) {
        if (code === undefined || code === null) return "cloud"
        if (code === 0) return day === 0 ? "moon" : "sunny"
        if (code <= 2) return "partly-cloudy"
        if (code === 3) return "cloud"
        if (code <= 48) return "fog"
        if (code <= 67 || (code >= 80 && code <= 82)) return "rain"
        if (code <= 86) return "snow"
        return "storm"
    }
    function timePart(value) { return value ? String(value).slice(11, 16) : "—" }
    function duration(value) {
        return value === null || value === undefined ? "—" :
            Math.floor(value / 3600) + "h " + Math.floor(value % 3600 / 60) + "min"
    }
    function moveMonth(delta) {
        let d = new Date(year, month + delta, 1)
        month = d.getMonth(); year = d.getFullYear()
    }
    function cells(y, m) {
        let start = new Date(y, m, 1).getDay()
        let days = new Date(y, m + 1, 0).getDate()
        return Array.from({length: 42}, (_, i) => i >= start && i < start + days ? i - start + 1 : 0)
    }
    function aqiName(value) {
        if (value === undefined || value === null) return "Sem dados"
        return value <= 50 ? "Boa" : value <= 100 ? "Moderada" : value <= 150 ? "Ruim para sensíveis" :
            value <= 200 ? "Ruim" : value <= 300 ? "Muito ruim" : "Perigosa"
    }
    function aqiColor(value) {
        if (value === undefined || value === null) return "#99a5b7"
        return value <= 50 ? "#86e7ca" : value <= 100 ? "#f2d68a" : value <= 150 ? "#ffaa68" : "#ff819d"
    }
    Timer { interval: 30000; running: deck.visible; repeat: true; onTriggered: deck.today = new Date() }

    component CopyText: Text {
        color: "#e9edf4"
        font.pixelSize: 13
        textFormat: Text.PlainText
        elide: Text.ElideRight
    }
    component Muted: CopyText { color: "#a3afc0"; font.pixelSize: 11 }
    component Pill: Button {
        id: pill
        property bool selected: false
        implicitHeight: 28
        focusPolicy: Qt.NoFocus
        hoverEnabled: true
        Accessible.name: text
        background: Rectangle {
            radius: 8
            color: pill.selected ? "#29483f" : pill.down ? "#394454" : pill.hovered ? "#303946" : "#202630"
            border.color: pill.selected ? deck.ink : "transparent"
        }
        contentItem: CopyText {
            text: pill.text; color: pill.selected ? deck.ink : "#e9edf4"
            font.pixelSize: 11; font.bold: pill.selected
            horizontalAlignment: Text.AlignHCenter; verticalAlignment: Text.AlignVCenter
        }
    }
    component Metric: Rectangle {
        id: tile
        property string label: ""
        property string value: "—"
        property var percent: null
        property color tint: deck.ink
        Layout.fillWidth: true
        implicitHeight: 55
        radius: 9; color: "#202630"
        ColumnLayout {
            anchors.fill: parent; anchors.margins: 8; spacing: 3
            Muted { text: tile.label; Layout.fillWidth: true }
            CopyText { text: tile.value; font.pixelSize: 15; font.bold: true; Layout.fillWidth: true }
            Rectangle {
                visible: tile.percent !== null && tile.percent !== undefined
                Layout.fillWidth: true; implicitHeight: 3; radius: 2; color: "#3b4555"
                Rectangle { height: parent.height; radius: 2; color: tile.tint
                    width: parent.width * Math.max(0, Math.min(100, Number(tile.percent))) / 100 }
            }
        }
    }
    component EmptyHint: CopyText {
        Layout.fillWidth: true
        wrapMode: Text.WordWrap; elide: Text.ElideNone; color: "#a3afc0"
        font.pixelSize: 12
    }
    RowLayout {
        Layout.fillWidth: true
        Pill { text: "‹"; implicitWidth: 34; onClicked: deck.closeRequested(); Accessible.name: "Voltar à Island" }
        ColumnLayout {
            Layout.fillWidth: true; spacing: 1
            Muted { text: "ISLAND / UTILIDADES"; color: deck.ink; font.letterSpacing: 1.1 }
            CopyText { text: deck.labels[deck.page - 1] || "Utilidades"; font.pixelSize: 18; font.bold: true }
        }
        Pill { text: "‹"; implicitWidth: 30; Accessible.name: "Página anterior"; onClicked: deck.navigate((deck.page + 7) % 9 + 1) }
        Muted { text: deck.page + "/9" }
        Pill { text: "›"; implicitWidth: 30; Accessible.name: "Próxima página"; onClicked: deck.navigate(deck.page % 9 + 1) }
    }
    GridLayout {
        Layout.fillWidth: true; columns: 3; rowSpacing: 4; columnSpacing: 4
        Repeater {
            model: deck.labels
            Pill {
                required property int index
                required property string modelData
                Layout.fillWidth: true
                text: modelData
                selected: deck.page === index + 1
                onClicked: deck.navigate(index + 1)
            }
        }
    }
    Rectangle { Layout.fillWidth: true; implicitHeight: 1; color: "#34404e" }

    // Downloads: graph of observed file writes, not an invented progress bar.
    ColumnLayout {
        visible: deck.page === 1; Layout.fillWidth: true; spacing: 6
        RowLayout {
            Layout.fillWidth: true
            ColumnLayout {
                Layout.fillWidth: true; spacing: 2
                Muted { text: (deck.downloads.count || 0) + " arquivos parciais" }
                CopyText { text: deck.bytes(deck.downloads.rate, true); font.pixelSize: 25; font.bold: true; color: deck.ink }
            }
            Pill { text: "Abrir pasta"; implicitWidth: 90; onClicked: deck.controller.openDownloads() }
        }
        Canvas {
            id: throughput
            property var samples: deck.downloads.history || []
            Layout.fillWidth: true; implicitHeight: 30
            onSamplesChanged: requestPaint()
            onWidthChanged: requestPaint()
            onPaint: {
                let c = getContext("2d"); c.reset(); c.strokeStyle = deck.ink; c.lineWidth = 2
                if (samples.length < 2) return
                let peak = Math.max(1, ...samples)
                c.beginPath()
                for (let i = 0; i < samples.length; i++) {
                    let x = i * width / (samples.length - 1), y = height - 2 - samples[i] / peak * (height - 4)
                    if (i === 0) c.moveTo(x, y); else c.lineTo(x, y)
                }
                c.stroke()
            }
        }
        ListView {
            id: downloadList
            Layout.fillWidth: true; implicitHeight: Math.min(count, 4) * 45
            model: deck.downloads.items || []; spacing: 4; clip: true
            delegate: Rectangle {
                required property var modelData
                width: downloadList.width; height: 41; radius: 8; color: "#202630"
                RowLayout {
                    anchors.fill: parent; anchors.margins: 8
                    ColumnLayout {
                        Layout.fillWidth: true; spacing: 1
                        CopyText { text: modelData.name; Layout.fillWidth: true; font.bold: true }
                        Muted { text: deck.bytes(modelData.bytes || 0, false) + " · " + modelData.state }
                    }
                    CopyText { text: deck.bytes(modelData.rate, true); color: deck.ink }
                }
            }
        }
        EmptyHint { visible: downloadList.count === 0; text: deck.downloads.available === false ? "Pasta Downloads indisponível." : "Nenhum arquivo parcial encontrado na pasta Downloads." }
        Muted { Layout.fillWidth: true; wrapMode: Text.WordWrap; elide: Text.ElideNone
            text: "Velocidade estimada pela gravação de arquivos. Total e tempo restante dependem do navegador." }
    }

    // File tray uses references, never deletes or moves the source.
    ColumnLayout {
        visible: deck.page === 2; Layout.fillWidth: true; spacing: 6
        RowLayout {
            Layout.fillWidth: true
            Pill { text: "+ Arquivos"; Layout.fillWidth: true; onClicked: deck.controller.pickFiles() }
            Pill { text: "+ Pasta"; Layout.fillWidth: true; onClicked: deck.controller.pickFolder() }
            Pill { text: "Copiar"; Layout.fillWidth: true; enabled: fileList.count > 0; onClicked: deck.controller.copyFiles() }
            Pill { text: "Limpar"; Layout.fillWidth: true; enabled: fileList.count > 0; onClicked: deck.controller.clearFiles() }
        }
        Rectangle {
            Layout.fillWidth: true; implicitHeight: 42; radius: 8
            color: fileDrop.containsDrag ? "#29483f" : "#171f29"; border.color: fileDrop.containsDrag ? deck.ink : "#3b4c5b"
            Muted { anchors.centerIn: parent; text: "Arraste arquivos ou pastas para cá" }
            DropArea {
                id: fileDrop; anchors.fill: parent
                onDropped: function(drop) {
                    if (drop.hasUrls) { deck.controller.addDropped(drop.urls); drop.acceptProposedAction() }
                }
            }
        }
        ListView {
            id: fileList; Layout.fillWidth: true; implicitHeight: Math.min(count, 4) * 42
            model: deck.controller ? deck.controller.files : []; spacing: 4; clip: true
            delegate: Rectangle {
                required property var modelData; required property int index
                width: fileList.width; height: 38; radius: 8; color: "#202630"
                RowLayout {
                    anchors.fill: parent; anchors.margins: 5
                    ColumnLayout {
                        Layout.fillWidth: true; spacing: 0
                        CopyText { Layout.fillWidth: true; text: modelData.name; font.bold: true }
                        Muted { text: modelData.directory ? "Pasta" : deck.bytes(modelData.bytes, false) }
                    }
                    Pill { text: "Local"; implicitWidth: 43; onClicked: deck.controller.revealFile(index) }
                    Pill { text: "×"; implicitWidth: 30; Accessible.name: "Remover da bandeja"; onClicked: deck.controller.removeFile(index) }
                }
            }
        }
        EmptyHint { text: "Até 20 referências nesta sessão. Remover da bandeja não apaga arquivos." }
    }

    ColumnLayout {
        visible: deck.page === 3; Layout.fillWidth: true; spacing: 6
        RowLayout {
            Layout.fillWidth: true
            Muted { Layout.fillWidth: true; text: deck.controller && deck.controller.clipboardEnabled ? "Histórico da sessão" : "Histórico desativado" }
            Pill { text: "Config"; implicitWidth: 58; onClicked: deck.settingsRequested() }
            Pill { text: "Limpar"; implicitWidth: 58; enabled: clipList.count > 0; onClicked: deck.controller.clearClipboard() }
        }
        ListView {
            id: clipList; Layout.fillWidth: true; implicitHeight: Math.min(count, 5) * 40
            model: deck.controller ? deck.controller.clipboardItems : []; spacing: 4; clip: true
            delegate: Rectangle {
                required property var modelData; required property int index
                width: clipList.width; height: 36; color: "#202630"; radius: 8
                RowLayout {
                    anchors.fill: parent; anchors.margins: 5
                    CopyText { Layout.fillWidth: true; text: modelData.text.replace(/\s+/g, " ") }
                    Muted { text: modelData.time }
                    Pill { text: "Copiar"; implicitWidth: 55; onClicked: deck.controller.restoreClipboard(index) }
                }
            }
        }
        EmptyHint { visible: clipList.count === 0; text: deck.controller && deck.controller.clipboardEnabled ? "Copie um texto para aparecer aqui." : "Ative no Island Config se quiser guardar os últimos textos copiados." }
        EmptyHint { text: "Apenas em memória. Não enviado ao celular ou à internet. Evite copiar senhas com o recurso ativo." }
    }

    ColumnLayout {
        visible: deck.page >= 4 && deck.page <= 6; Layout.fillWidth: true; spacing: 6
        RowLayout {
            Layout.fillWidth: true
            ColumnLayout {
                Layout.fillWidth: true; spacing: 1
                CopyText { Layout.fillWidth: true; text: deck.weather.city || "Escolha sua cidade"; font.bold: true; font.pixelSize: 16 }
                Muted { Layout.fillWidth: true; text: deck.weather.region || ""; visible: text.length > 0 }
            }
            Pill { text: "Config"; implicitWidth: 60; onClicked: deck.settingsRequested() }
        }
        EmptyHint { visible: deck.weather.status !== "ok"; text: deck.weather.status === "not_found" ? "Cidade não encontrada. Confira o nome no Config." :
            deck.weather.status === "offline" ? "Sem conexão com a previsão. Tentaremos novamente." : "Configure a cidade no Island Config. Nenhuma localização automática é usada." }
        ColumnLayout {
            visible: deck.weather.status === "ok" && deck.page === 4; Layout.fillWidth: true
            RowLayout {
                Layout.fillWidth: true
                WeatherIcon { Layout.preferredWidth: 58; Layout.preferredHeight: 58; iconName: deck.weatherIcon(deck.current.weather_code, deck.current.is_day) }
                ColumnLayout {
                    Layout.fillWidth: true
                    CopyText { text: deck.number(deck.current.temperature_2m, "°C"); font.pixelSize: 31; font.bold: true; color: deck.ink }
                    CopyText { Layout.fillWidth: true; text: deck.weatherName(deck.current.weather_code) }
                    Muted { text: "Sensação " + deck.number(deck.current.apparent_temperature, "°") + " · Máx. " + deck.number(deck.weather.max, "°") + " / Mín. " + deck.number(deck.weather.min, "°") }
                }
            }
            RowLayout {
                Layout.fillWidth: true
                Metric { label: "Vento"; value: deck.number(deck.current.wind_speed_10m, " km/h", 1) }
                Metric { label: "Umidade"; value: deck.number(deck.current.relative_humidity_2m, "%") }
            }
            RowLayout {
                Layout.fillWidth: true; spacing: 2
                Repeater {
                    model: deck.weather.hours || []
                    delegate: ColumnLayout {
                        required property var modelData; Layout.fillWidth: true; spacing: 2
                        Muted { Layout.alignment: Qt.AlignHCenter; text: modelData.time }
                        WeatherIcon { Layout.alignment: Qt.AlignHCenter; Layout.preferredWidth: 25; Layout.preferredHeight: 25; iconName: deck.weatherIcon(modelData.code, modelData.day) }
                        CopyText { Layout.alignment: Qt.AlignHCenter; text: deck.number(modelData.temp, "°"); font.bold: true }
                    }
                }
            }
        }
        ColumnLayout {
            visible: deck.weather.status === "ok" && deck.page === 5; Layout.fillWidth: true; spacing: 6
            RowLayout {
                Layout.fillWidth: true
                Metric { label: "Nascer do sol"; value: deck.timePart(deck.weather.sunrise); tint: "#f2d68a" }
                Metric { label: "Pôr do sol"; value: deck.timePart(deck.weather.sunset); tint: "#ffaa68" }
            }
            RowLayout {
                Layout.fillWidth: true
                WeatherIcon { Layout.preferredWidth: 42; Layout.preferredHeight: 42; iconName: "moon" }
                ColumnLayout {
                    Layout.fillWidth: true
                    CopyText { text: (deck.weather.moon || {}).phase || "—"; font.bold: true }
                    Muted { text: deck.number((deck.weather.moon || {}).lit, "%") + " iluminada · estimativa" }
                }
                Muted { text: deck.duration(deck.weather.daylight) + " de luz" }
            }
            GridLayout {
                Layout.fillWidth: true; columns: 3
                Metric { label: "UV"; value: deck.number(deck.weather.uv, "", 1) }
                Metric { label: "Visibilidade"; value: deck.weather.visibility == null ? "—" : deck.number(deck.weather.visibility / 1000, " km", 1) }
                Metric { label: "Pressão"; value: deck.number(deck.current.surface_pressure, " hPa") }
            }
        }
        ColumnLayout {
            visible: deck.weather.status === "ok" && deck.page === 6; Layout.fillWidth: true; spacing: 6
            RowLayout {
                Layout.fillWidth: true
                CopyText { text: deck.number(deck.air.us_aqi, ""); font.pixelSize: 36; color: deck.aqiColor(deck.air.us_aqi); font.bold: true }
                ColumnLayout {
                    Layout.fillWidth: true
                    CopyText { text: deck.aqiName(deck.air.us_aqi); font.bold: true; color: deck.aqiColor(deck.air.us_aqi) }
                    Muted { text: "US AQI · estimativa atmosférica" }
                }
            }
            GridLayout {
                Layout.fillWidth: true; columns: 3
                Repeater {
                    model: [{name:"PM2.5", value:deck.air.pm2_5}, {name:"PM10",value:deck.air.pm10},
                        {name:"NO₂",value:deck.air.nitrogen_dioxide}, {name:"SO₂",value:deck.air.sulphur_dioxide},
                        {name:"O₃",value:deck.air.ozone}, {name:"CO",value:deck.air.carbon_monoxide}]
                    Metric { required property var modelData; label: modelData.name; value: deck.number(modelData.value, " µg/m³", 1) }
                }
            }
        }
        Muted { visible: deck.weather.status === "ok"; Layout.fillWidth: true; text: deck.page === 6 ? "Open-Meteo · CAMS" : "Open-Meteo · horário local da cidade" }
    }

    ColumnLayout {
        visible: deck.page === 7; Layout.fillWidth: true; spacing: 6
        RowLayout {
            Layout.fillWidth: true
            Pill { text: "‹"; implicitWidth: 32; onClicked: deck.moveMonth(-1); Accessible.name: "Mês anterior" }
            CopyText { Layout.fillWidth: true; horizontalAlignment: Text.AlignHCenter; font.bold: true; font.pixelSize: 16
                text: ["Janeiro","Fevereiro","Março","Abril","Maio","Junho","Julho","Agosto","Setembro","Outubro","Novembro","Dezembro"][deck.month] + " " + deck.year }
            Pill { text: "Hoje"; implicitWidth: 52; onClicked: { deck.today = new Date(); deck.month = deck.today.getMonth(); deck.year = deck.today.getFullYear() } }
            Pill { text: "›"; implicitWidth: 32; onClicked: deck.moveMonth(1); Accessible.name: "Próximo mês" }
        }
        GridLayout {
            Layout.fillWidth: true; columns: 7; rowSpacing: 3; columnSpacing: 3
            Repeater { model: ["D","S","T","Q","Q","S","S"]; Muted { required property string modelData; Layout.fillWidth: true; horizontalAlignment: Text.AlignHCenter; text: modelData } }
            Repeater {
                model: deck.cells(deck.year, deck.month)
                Rectangle {
                    required property int modelData
                    readonly property bool isToday: modelData === deck.today.getDate() && deck.month === deck.today.getMonth() && deck.year === deck.today.getFullYear()
                    Layout.fillWidth: true; implicitHeight: 24; radius: 6
                    color: isToday ? deck.ink : modelData ? "#202630" : "transparent"
                    CopyText { anchors.centerIn: parent; text: modelData || ""; color: parent.isToday ? "#10251e" : "#e9edf4"; font.bold: parent.isToday }
                }
            }
        }
    }

    GridLayout {
        visible: deck.page === 8; Layout.fillWidth: true; columns: 2; columnSpacing: 6; rowSpacing: 6
        Metric { label: "CPU"; value: deck.number(deck.hardware.cpu, "%"); percent: deck.hardware.cpu }
        Metric { label: "GPU · motor 3D"; value: deck.number(deck.hardware.gpu, "%"); percent: deck.hardware.gpu; tint: "#a99bf5" }
        Metric { label: "RAM"; value: deck.hardware.ram_used == null ? "—" : deck.number(deck.hardware.ram_used, "", 1) + " / " + deck.number(deck.hardware.ram_total, " GB", 1); percent: deck.hardware.ram }
        Metric { label: "Disco · volume do usuário"; value: deck.number(deck.hardware.disk, "%"); percent: deck.hardware.disk }
        Metric { label: "Rede · envio"; value: deck.number(deck.hardware.up, " Mbps", 1) }
        Metric { label: "Rede · recebimento"; value: deck.number(deck.hardware.down, " Mbps", 1) }
    }

    ColumnLayout {
        visible: deck.page === 9; Layout.fillWidth: true; spacing: 6
        Muted { text: (deck.devices || []).length + " dispositivos detectados" }
        ListView {
            id: bluetoothList; Layout.fillWidth: true; implicitHeight: Math.min(count, 5) * 43
            model: deck.devices || []; spacing: 4; clip: true
            delegate: Rectangle {
                required property var modelData
                width: bluetoothList.width; height: 39; radius: 8; color: "#202630"
                RowLayout {
                    anchors.fill: parent; anchors.margins: 8; spacing: 8
                    Rectangle { width: 8; height: 8; radius: 4; color: deck.ink }
                    CopyText { Layout.fillWidth: true; text: modelData.name || "Dispositivo Bluetooth" }
                    CopyText { text: modelData.battery == null ? "Sem nível" : deck.number(modelData.battery, "%"); color: deck.ink }
                    Rectangle {
                        visible: modelData.battery != null; width: 28; height: 11; radius: 3; border.color: "#748ea0"; color: "transparent"
                        Rectangle { x: 2; y: 2; height: parent.height - 4; radius: 2; color: deck.ink; width: (parent.width - 4) * Math.max(0, Math.min(100, modelData.battery || 0)) / 100 }
                    }
                }
            }
        }
        EmptyHint { visible: bluetoothList.count === 0; text: "Nenhum dispositivo conectado detectado pelo Windows." }
        Muted { Layout.fillWidth: true; wrapMode: Text.WordWrap; elide: Text.ElideNone; text: "A bateria depende do suporte do dispositivo e do driver." }
    }
}
