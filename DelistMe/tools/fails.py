"""Prints any failed test with its message."""
import glob,xml.etree.ElementTree as E
n=0
for f in glob.glob('app/build/test-results/testDebugUnitTest/*.xml'):
    for t in E.parse(f).getroot().iter('testcase'):
        n+=1
        for x in t.findall('failure'): print('FAILED',t.get('name'),'\n ',(x.get('message') or '')[:700],'\n ',[l.strip() for l in x.text.splitlines() if 'uk.jj' in l][:2])
print(n,'tests')
