# Icône Ouranos v2 : génère SVG (aperçu) + VectorDrawables Android depuis les mêmes formes.
import math
def circ(cx,cy,r): return f"M{cx-r:.2f},{cy:.2f}a{r},{r} 0,1 1,{2*r},0a{r},{r} 0,1 1,{-2*r},0z"
def sparkle(x,y,L,w=None):
    w=w or L*0.18
    return (f"M{x},{y-L}Q{x+w},{y-w} {x+L},{y}Q{x+w},{y+w} {x},{y+L}"
            f"Q{x-w},{y+w} {x-L},{y}Q{x-w},{y-w} {x},{y-L}z")
def ring(cx,cy,r,w):  # anneau plein (pour un trait fin)
    return circ(cx,cy,r+w/2)+circ(cx,cy,r-w/2)
C=54; R=24  # sphère
# Elements: (path, fill) où fill = ('solid', '#AARRGGBB') | ('lin', x1,y1,x2,y2,[(off,col)..]) | ('rad', cx,cy,r,[(off,col)..])
def hexa(c):  # #AARRGGBB -> (rgb, alpha)
    return '#'+c[3:], int(c[1:3],16)/255
BG=[('M0,0h108v108h-108z',('lin',0,0,108,108,[(0,'#FF0E1A6E'),(0.55,'#FF2A1696'),(1,'#FF7A22E6')]))]
FG=[]
# halo diffus autour de la sphère
FG.append((circ(C,C,34),('rad',C,C-2,34,[(0,'#557A6BFF'),(0.7,'#227A6BFF'),(1,'#007A6BFF')])))
# arc lumineux au-dessus (portion d'anneau r=31, épaisseur variable approx. par 2 arcs)
a1,a2=math.radians(200),math.radians(340)
def pt(r,a): return C+r*math.cos(a), C+r*math.sin(a)
ro,ri=31.8,30.6
p1=pt(ro,a1);p2=pt(ro,a2);p3=pt(ri,a2);p4=pt(ri,a1)
arc=f"M{p1[0]:.2f},{p1[1]:.2f}A{ro},{ro} 0,0 1,{p2[0]:.2f},{p2[1]:.2f}L{p3[0]:.2f},{p3[1]:.2f}A{ri},{ri} 0,0 0,{p4[0]:.2f},{p4[1]:.2f}z"
FG.append((arc,('lin',C-31,C,C+31,C,[(0,'#008FA8FF'),(0.5,'#FFFFFFFF'),(1,'#00C07BFF')])))
# sphère
FG.append((circ(C,C,R),('lin',C-R,C-R,C+R,C+R,[(0,'#FF3F7BEA'),(0.45,'#FF1E2A9A'),(1,'#FF7B3AE8')])))
# reflet bord haut-gauche
FG.append((circ(C,C,R),('rad',C-14,C-14,22,[(0,'#6699E0FF'),(0.5,'#2299E0FF'),(1,'#0099E0FF')])))
# collines en bas de la sphère (découpées par la sphère)
CLIP=circ(C,C,R)
HILLS=[("M28,68 C36,63 44,65 50,70 C56,66 66,62 80,64 L80,80 L28,80z",('solid','#553A5BE0')),
       ("M28,73 C40,70 52,72 60,75 C66,72 74,70 80,70 L80,80 L28,80z",('solid','#557B4BF0'))]
# étoiles fines
for x,y,r in [(44,38,0.35),(60,36,0.3),(66,44,0.35),(40,58,0.3),(58,56,0.3),(48,48,0.3),(70,50,0.3),(36,48,0.3)]:
    FG.append((circ(x,y,r),('solid','#CCFFFFFF')))
# anneau-constellation
cr=10.5
FG.append((ring(C,C,cr,0.35),('solid','#DDE8E0FF')))
for ang in [45,135,180,225,315,0]:
    x,y=pt(cr,math.radians(ang)); s=1.2 if ang in (0,180) else 0.95
    FG.append((circ(round(x,2),round(y,2),s*1.8),('rad',round(x,2),round(y,2),s*1.8,[(0,'#88FFFFFF'),(1,'#00FFFFFF')])))
    FG.append((circ(round(x,2),round(y,2),s),('solid','#FFFFFFFF')))
for x,y in [(C,C-cr),(C,C+cr)]:
    FG.append((circ(x,y,4),('rad',x,y,4,[(0,'#AAFFFFFF'),(1,'#00FFFFFF')])))
    FG.append((sparkle(x,y,5.2,0.38),('solid','#FFFFFFFF')))
# petites étincelles
for x,y,L in [(38,57,2.2),(67,38,2.0),(66,66,1.5),(40,40,1.0)]:
    FG.append((sparkle(x,y,L,0.22),('solid','#FFFFFFFF')))

def svg_fill(f,i,defs):
    if f[0]=='solid':
        c,a=hexa(f[1]); return f'fill="{c}" fill-opacity="{a:.3f}"'
    gid=f'g{i}'
    stops=''.join(f'<stop offset="{o}" stop-color="{hexa(c)[0]}" stop-opacity="{hexa(c)[1]:.3f}"/>' for o,c in f[-1])
    if f[0]=='lin': defs.append(f'<linearGradient id="{gid}" gradientUnits="userSpaceOnUse" x1="{f[1]}" y1="{f[2]}" x2="{f[3]}" y2="{f[4]}">{stops}</linearGradient>')
    else: defs.append(f'<radialGradient id="{gid}" gradientUnits="userSpaceOnUse" cx="{f[1]}" cy="{f[2]}" r="{f[3]}">{stops}</radialGradient>')
    return f'fill="url(#{gid})"'
def svg(clip_preview):
    defs=[];body=[];i=0
    for d,f in BG+FG[:4]:
        i+=1; body.append(f'<path d="{d}" fill-rule="evenodd" {svg_fill(f,i,defs)}/>')
    body.append('<clipPath id="sph"><path d="%s"/></clipPath><g clip-path="url(#sph)">'%CLIP)
    for d,f in HILLS: i+=1; body.append(f'<path d="{d}" {svg_fill(f,i,defs)}/>')
    body.append('</g>')
    for d,f in FG[4:]:
        i+=1; body.append(f'<path d="{d}" fill-rule="evenodd" {svg_fill(f,i,defs)}/>')
    inner=''.join(body)
    if clip_preview: inner=f'<clipPath id="mask"><rect x="18" y="18" width="72" height="72" rx="20"/></clipPath><g clip-path="url(#mask)">{inner}</g>'
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="432" height="432" viewBox="18 18 72 72"><defs>{"".join(defs)}</defs>{inner}</svg>'
open('preview.svg','w').write(svg(True))

def vd_path(d,f,ind='    '):
    if f[0]=='solid': return f'{ind}<path android:fillType="evenOdd" android:fillColor="{f[1]}" android:pathData="{d}" />\n'
    items=''.join(f'{ind}            <item android:offset="{o}" android:color="{c}" />\n' for o,c in f[-1])
    if f[0]=='lin': g=f'android:type="linear" android:startX="{f[1]}" android:startY="{f[2]}" android:endX="{f[3]}" android:endY="{f[4]}"'
    else: g=f'android:type="radial" android:centerX="{f[1]}" android:centerY="{f[2]}" android:gradientRadius="{f[3]}"'
    return (f'{ind}<path android:fillType="evenOdd" android:pathData="{d}">\n{ind}    <aapt:attr name="android:fillColor">\n'
            f'{ind}        <gradient {g}>\n{items}{ind}        </gradient>\n{ind}    </aapt:attr>\n{ind}</path>\n')
HEAD='''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
'''
open('ic_launcher_background.xml','w').write(HEAD+''.join(vd_path(d,f) for d,f in BG)+'</vector>\n')
fg=HEAD+''.join(vd_path(d,f) for d,f in FG[:4])
fg+=f'    <group>\n        <clip-path android:pathData="{CLIP}" />\n'+''.join(vd_path(d,f,'        ') for d,f in HILLS)+'    </group>\n'
fg+=''.join(vd_path(d,f) for d,f in FG[4:])+'</vector>\n'
open('ic_launcher_foreground.xml','w').write(fg)
