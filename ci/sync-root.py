#!/usr/bin/env python3
"""Copies the settings code and the settings screen from the ports sources (ports/src, with //#if MC blocks) into the root
1.21.1 project as plain Java, and the version-free settings code into ports/forge-1.12.2.
usage: python3 ci/sync-root.py   (from the repo root)"""
import os, re

MC = (1, 21, 1)

def ver(s):
    return tuple(int(x) for x in s.split('.'))

def cmp(a, b):
    n = max(len(a), len(b)); a = a + (0,) * (n - len(a)); b = b + (0,) * (n - len(b))
    return (a > b) - (a < b)

# Loader terms, like ports/shared.gradle. The root project is Forge + NeoForge 1.21.1 (never Fabric, never Java 8);
# FORGE / NEOFORGE are only known inside the loader's own folder.
FLAGS = {'FABRIC': False, 'JAVA8': False}

def term(t):
    t = t.strip()
    if t.startswith('!'):
        return not term(t[1:])
    if t in FLAGS:
        return FLAGS[t]
    m = re.fullmatch(r'MC\s*(>=|<=|>|<|==|!=)\s*([\d.]+)', t)
    if not m:
        raise SystemExit('unknown term: ' + t)
    c = cmp(MC, ver(m.group(2)))
    return {'>=': c >= 0, '<=': c <= 0, '>': c > 0, '<': c < 0, '==': c == 0, '!=': c != 0}[m.group(1)]

def ev(expr):
    return any(all(term(t) for t in part.split('&&')) for part in expr.split('||'))

def preprocess(text):
    out, stack, active = [], [], True
    for line in text.split('\n'):
        t = line.strip()
        if t.startswith('//#if '):
            c = ev(t[6:]); stack.append([active, c]); active = active and c; out.append(''); continue
        if t.startswith('//#elif '):
            top = stack[-1]; c = (not top[1]) and ev(t[8:])
            if c: top[1] = True
            active = top[0] and c; out.append(''); continue
        if t == '//#else':
            top = stack[-1]; active = top[0] and not top[1]; top[1] = True; out.append(''); continue
        if t == '//#endif':
            active = stack.pop()[0]; out.append(''); continue
        out.append(line if active else '')
    if stack:
        raise SystemExit('unclosed //#if')
    return '\n'.join(out)

def copy(src, *dst):
    text = preprocess(open(src).read())
    for d in dst:
        os.makedirs(os.path.dirname(d), exist_ok=True)
        open(d, 'w').write(text)


P = 'com/cosmiclogic/logiclib/'
for f in ('LogicConfig', 'ConfigSelfTest', 'SettingsForm', 'LogicColor', 'ConfigWatcher', 'HudSpot', 'Presets', 'PresetPage', 'SettingsText'):
    copy(f'ports/src/common/{P}config/{f}.java', f'common/src/main/java/{P}config/{f}.java', f'ports/forge-1.12.2/src/main/java/{P}config/{f}.java')
for f in ('ConfigScreens', 'LogicConfigScreen', 'LogicColorScreen', 'LogicHudScreen', 'LogicPresetScreen', 'LogicDraw', 'ScreenSelfTest'):
    copy(f'ports/src/common/{P}client/{f}.java', f'common/src/main/java/{P}client/{f}.java')
for loader, name in (('forge', 'Forge'), ('neoforge', 'NeoForge')):
    copy(f'ports/src/{loader}/{P}client/{name}ConfigScreens.java', f'{loader}/src/main/java/{P}client/{name}ConfigScreens.java')
print('root project synced from ports/src for Minecraft 1.21.1')
