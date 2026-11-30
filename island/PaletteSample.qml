import QtQuick

Canvas {
    id: sample
    width: 16; height: 16; opacity: 0
    property string source: ""
    property string previous: ""
    property color fallback: "#657384"
    property color dominant: fallback
    property color highlight: fallback
    property bool ready: false
    function refresh() {
        if (previous && previous !== source) unloadImage(previous)
        previous = source
        dominant = fallback
        highlight = fallback
        ready = false
        if (source) {
            if (isImageLoaded(source)) requestPaint()
            else loadImage(source)
        }
    }
    onSourceChanged: if (available) refresh()
    onAvailableChanged: if (available) refresh()
    onImageLoaded: requestPaint()
    onPaint: {
        if (!source || !isImageLoaded(source)) return
        const ctx = getContext("2d")
        ctx.clearRect(0,0,16,16)
        ctx.drawImage(source,0,0,16,16)
        const pixels = ctx.getImageData(0,0,16,16).data
        const bins = {}
        for (let i=0;i<pixels.length;i+=4) {
            if (pixels[i+3]<128) continue
            const r=pixels[i], g=pixels[i+1], b=pixels[i+2]
            const key=(r>>5)*64+(g>>5)*8+(b>>5)
            const bin=bins[key] || (bins[key]={count:0,r:0,g:0,b:0})
            bin.count++; bin.r+=r; bin.g+=g; bin.b+=b
        }
        let largest=0, best=0
        for (const key in bins) {
            const bin=bins[key], n=bin.count
            const color=Qt.rgba(bin.r/(255*n),bin.g/(255*n),bin.b/(255*n),1)
            if (n>largest) { largest=n; dominant=color }
            const weight=n*(0.05+color.hslSaturation)*(0.1+1-Math.abs(2*color.hslLightness-1))
            if (weight>best) { best=weight; highlight=color }
        }
        ready=largest>0
    }
}
