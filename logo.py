from PIL import Image,ImageDraw
S=1728
def fg():
    im=Image.new('RGBA',(S,S),(0,0,0,0));d=ImageDraw.Draw(im);c=S//2
    # ondes Wi-Fi
    for r,col in [(470,(255,255,255,255)),(320,(255,255,255,255)),(170,(245,181,23,255))]:
        cy=900;w=82
        d.arc([c-r,cy-r,c+r,cy+r],222,318,fill=col,width=w)
        import math
        for a in (222,318):
            x=c+(r-w/2)*math.cos(math.radians(a));y=cy+(r-w/2)*math.sin(math.radians(a));d.ellipse([x-w/2,y-w/2,x+w/2,y+w/2],fill=col)
    d.ellipse([c-62,838,c+62,962],fill=(245,181,23,255))
    # serveur
    d.rounded_rectangle([c-330,1035,c+330,1235],60,fill=(255,255,255,255))
    for i,col in enumerate([(23,166,115,255),(245,181,23,255)]):
        x=c-240+i*100;d.ellipse([x-30,1105,x+30,1165],fill=col)
    d.rounded_rectangle([c+10,1115,c+260,1155],20,fill=(11,110,79,255))
    return im
def bg():
    a,b=(6,62,49),(23,166,115);g=Image.new('RGB',(2,2))
    g.putdata([b,tuple((x+y)//2 for x,y in zip(a,b)),tuple((x+y)//2 for x,y in zip(a,b)),a])
    return g.resize((S,S),Image.BILINEAR).convert('RGBA')
f=fg();b=bg()
f.resize((432,432),Image.LANCZOS).save('res/drawable-nodpi/icon_fg.png')
b.resize((432,432),Image.LANCZOS).save('res/drawable-nodpi/icon_bg.png')
full=Image.alpha_composite(b,f).crop((288,288,1440,1440))
m=Image.new('L',full.size,0);ImageDraw.Draw(m).rounded_rectangle([0,0,1151,1151],270,fill=255);full.putalpha(m)
full.resize((512,512),Image.LANCZOS).save('res/drawable-nodpi/logo_mark.png')
full.resize((512,512),Image.LANCZOS).save('/mnt/user-data/outputs/AfroWebServ-logo.png')
