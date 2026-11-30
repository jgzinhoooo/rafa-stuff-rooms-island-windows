import QtQuick
Image {
    id:face
    property var person
    fillMode:Image.PreserveAspectCrop;verticalAlignment:Image.AlignTop;clip:true
    onPersonChanged:{
        source=""
        if (["125824","260740"].includes(String(person?.athlete))) source=Qt.resolvedUrl("portraits/"+person.athlete+".jpg")
        else requestPortrait()
    }
    Image {anchors.fill:parent;visible:face.status!==Image.Ready;source:face.person?.logo||"";fillMode:Image.PreserveAspectFit}
    function requestPortrait(){
        const id=String(person?.athlete||"")
        if(!id)return
        const request=new XMLHttpRequest()
        request.open("GET","https://site.web.api.espn.com/apis/common/v3/sports/soccer/all/athletes/"+encodeURIComponent(id))
        request.onreadystatechange=function(){
            if(request.readyState!==4 || request.status!==200 || String(face.person?.athlete)!==id)return
            try {
                const athlete=JSON.parse(request.responseText).athlete
                if(String(athlete?.id)!==id)return
                const image=athlete.headshot
                const url=typeof image==="string"?image:image?.href
                if(url && url.startsWith("https://"))face.source=url
            }catch(error){}
        }
        request.send()
    }
}
