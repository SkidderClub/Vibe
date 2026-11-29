#!/usr/bin/env python
"""Check every Mixin injection point in src/main/java/dev/vibe/mixin against real bytecode.

For each @Inject / @Redirect / @ModifyVariable|Constant|Args target, this resolves the mixin's
target class, disassembles it from the Forge development jar and verifies that the referenced
member (owner + name + descriptor) actually exists in the named method.

That catches the mistakes Mixin only reports after a full client launch:

  * wrong owner for an inherited field (`this.onGround` is emitted with the current class)
  * super calls emitted with the direct superclass as owner
  * a call made on a subclass (`WorldClient.getRainStrength`) instead of the declared type
  * a malformed descriptor (`Lfoo/Bar.method(...)` without the `;`)
  * a member that simply is not called from that method

It does not verify ordinals, redirect handler receivers or constant values; those still need a run.

Usage: python tools/mixin-audit.py [--keep]
"""

import os
import re
import shutil
import subprocess
import sys
import zipfile

ROOT = 'src/main/java/dev/vibe/mixin'
JAR = ('D:/.gradle/caches/unimined/net/minecraft/minecraft/1.8.9/MinecraftForge-FG2/'
       '1.8.9-11.15.1.2318-1.8.9/mcp-stable-22-1.8.9-searge-1.8.9/'
       'forge-1.8.9-MinecraftForge-FG2-merged+MinecraftForge-FG2+forge-1.8.9-11.15.1.2318-1.8.9'
       '+fixForge-mcp-at.jar')
EXTRACT = 'build/mixin-audit-classes'
CACHE = 'build/mixin-audit-dumps'


def ensure_classes():
    if os.path.isdir(EXTRACT) and os.listdir(EXTRACT):
        return
    os.makedirs(EXTRACT, exist_ok=True)
    with zipfile.ZipFile(JAR) as jar:
        jar.extractall(EXTRACT)


def dump(cls):
    os.makedirs(CACHE, exist_ok=True)
    path = os.path.join(CACHE, cls + '.txt')
    if not os.path.exists(path) or os.path.getsize(path) == 0:
        result = subprocess.run(
            ['javap', '-p', '-c', '-classpath', EXTRACT, cls],
            capture_output=True, text=True, encoding='utf-8', errors='ignore')
        with open(path, 'w', encoding='utf-8') as handle:
            handle.write(result.stdout)
    with open(path, encoding='utf-8', errors='ignore') as handle:
        return handle.read()


def methods(text):
    out = {}
    current = None
    body = []
    for line in text.split('\n'):
        header = (line.startswith('  ') and not line.startswith('   ')
                  and '(' in line and line.rstrip().endswith(';'))
        if header:
            if current:
                out.setdefault(current, []).append('\n'.join(body))
            current = line.strip()
            body = []
        elif current is not None:
            body.append(line)
    if current:
        out.setdefault(current, []).append('\n'.join(body))
    return out


def close_paren(text, index):
    depth = 0
    while index < len(text):
        if text[index] == '(':
            depth += 1
        elif text[index] == ')':
            depth -= 1
            if depth == 0:
                return index
        index += 1
    return -1


def resolve(text, simple):
    if '.' in simple:
        return simple
    match = re.search(r'import\s+([\w\.]+)\.' + re.escape(simple) + r';', text)
    return match.group(1) + '.' + simple if match else None


def main():
    ensure_classes()
    problems = 0
    checked = 0
    for dirpath, _, files in os.walk(ROOT):
        for name in sorted(files):
            if not name.endswith('.java'):
                continue
            path = os.path.join(dirpath, name)
            with open(path, encoding='utf-8') as handle:
                source = handle.read()
            mixin = re.search(r'@Mixin\(\s*(?:value\s*=\s*)?([\w\.]+)\.class', source)
            if not mixin:
                continue
            target = resolve(source, mixin.group(1))
            if not target:
                print('UNRESOLVED target %s in %s' % (mixin.group(1), path))
                problems += 1
                continue
            for annotation in re.finditer(r'@(Inject|Redirect|ModifyVariable|ModifyConstant|ModifyArgs|ModifyArg)\s*\(', source):
                end = close_paren(source, annotation.end() - 1)
                spec = source[annotation.start():end + 1]
                method = re.search(r'method\s*=\s*"([^"]+)"', spec)
                member = re.search(r'target\s*=\s*"([^"]+)"', spec)
                if not method or not member:
                    continue
                checked += 1
                table = methods(dump(target))
                method_name = method.group(1).split('(')[0]
                candidates = [key for key in table if key.split('(')[0].split()[-1] == method_name]
                where = '%s %s.%s' % (name, target, method.group(1))
                if not candidates:
                    print('NO-METHOD  %s -> %s' % (where, member.group(1)))
                    problems += 1
                    continue
                field = re.match(r'L([^;]+);(\w+):(\S+)$', member.group(1))
                call = re.match(r'L([^;]+);(\w+)(\(.*\)\S+)$', member.group(1))
                if field:
                    owner, member_name, member_desc = field.groups()
                elif call:
                    owner, member_name, member_desc = call.groups()
                else:
                    print('BAD-DESC   %s -> %s' % (where, member.group(1)))
                    problems += 1
                    continue
                hit = False
                for key in candidates:
                    for body in table[key]:
                        for found in re.finditer(r'// (?:Field|Method) (?:([\w/\$]+)\.)?([\w\$<>]+):(\S+)', body):
                            found_owner = found.group(1) or target.replace('.', '/')
                            if (found_owner == owner and found.group(2) == member_name
                                    and found.group(3) == member_desc):
                                hit = True
                if not hit:
                    print('NO-TARGET  %s -> %s.%s%s' % (where, owner, member_name, member_desc))
                    problems += 1
    if '--keep' not in sys.argv:
        shutil.rmtree(EXTRACT, ignore_errors=True)
        shutil.rmtree(CACHE, ignore_errors=True)
    print('checked %d injection points, %d problems' % (checked, problems))
    return 1 if problems else 0


if __name__ == '__main__':
    sys.exit(main())
