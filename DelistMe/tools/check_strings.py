"""Lists any wording the code uses but the file lacks, and any wording nothing uses."""
import re,glob
x=open('app/src/main/res/values/strings.xml').read()
have=set(re.findall(r'<string name="(\w+)"',x)); hp=set(re.findall(r'<plurals name="(\w+)"',x))
code=''.join(open(f).read() for f in glob.glob('app/src/main/java/**/*.kt',recursive=True))
used=set(re.findall(r'R\.string\.(\w+)',code))-{'app_name'}; up=set(re.findall(r'R\.plurals\.(\w+)',code))
print('missing:',sorted(used-have),sorted(up-hp)); print('unused:',sorted(have-used),sorted(hp-up)); print(len(have)+len(hp),'entries')
