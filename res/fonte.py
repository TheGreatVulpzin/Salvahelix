"""Converte os bitmaps de 13 px da "MS Sans Serif" do Wine (LGPL 2.1) em TrueType de pixels quadrados.
O negrito e feito como o Windows fazia: o mesmo desenho repetido um pixel a direita."""
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont
from PIL import ImageFont
SRC='/usr/share/wine/fonts/ms_sans_serif.ttf'; P=100
cps=sorted(c for c in TTFont(SRC).getBestCmap() if c>=32); f=ImageFont.truetype(SRC,13,layout_engine=ImageFont.Layout.BASIC)
asc=f.getmetrics()[0]
for bold in(0,1):
    order=['.notdef']; cm={}; gl={'.notdef':TTGlyphPen(None).glyph()}; mt={'.notdef':(6*P,0)}
    for c in cps:
        ch=chr(c); m,off=f.getmask2(ch,mode='1'); w,h=m.size; pen=TTGlyphPen(None); px=set()
        for y in range(h):
            for x in range(w):
                if m.getpixel((x,y)): px|={(x+off[0]+k,y+off[1]) for k in range(1+bold)}
        for y in sorted({b for a,b in px}):
            xs=sorted(a for a,b in px if b==y); s=xs[0]; q=s
            for x in xs[1:]+[None]:
                if x is not None and x==q+1: q=x; continue
                t=(asc-y)*P; b=t-P; pen.moveTo((s*P,b)); pen.lineTo((s*P,t)); pen.lineTo(((q+1)*P,t)); pen.lineTo(((q+1)*P,b)); pen.closePath(); s=q=x
        n='u%04X'%c; order.append(n); cm[c]=n; gl[n]=pen.glyph(); mt[n]=((round(f.getlength(ch))+bold)*P,0)
    fb=FontBuilder(13*P,isTTF=True); fb.setupGlyphOrder(order); fb.setupCharacterMap(cm); fb.setupGlyf(gl)
    fb.setupHorizontalMetrics({n:(a,getattr(gl[n],'xMin',0) or 0) for n,(a,_) in mt.items()}); fb.setupHorizontalHeader(ascent=asc*P,descent=-(13-asc)*P)
    fb.setupNameTable({'familyName':'Salvahelix Sans','styleName':'Bold' if bold else 'Regular','fullName':'Salvahelix Sans'+(' Bold' if bold else ''),'psName':'SalvahelixSans-'+('Bold' if bold else 'Regular'),'uniqueFontIdentifier':'SalvahelixSans-'+str(bold),'version':'Version 1.1','copyright':'Copyright (C) 2004 Huw D M Davies, Dmitry Timoshkov. LGPL 2.1. Modificada para o Salvahelix (2026).'}); fb.setupOS2(sTypoAscender=asc*P,usWinAscent=asc*P,usWinDescent=(13-asc)*P); fb.setupPost()
    fb.save('bold.ttf' if bold else 'regular.ttf')
print('ascent',asc,len(cps))
