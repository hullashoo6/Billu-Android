import re, pathlib
base = pathlib.Path(r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\engine\src\main\kotlin\app\sahayak\engine")
ren = {"GREETING": "GREET_WORD", "THANKS": "THANKS_WORD", "HELP": "HELP_WORD", "WHO_ARE_YOU": "IDENTITY_Q", "CALCULATE": "CALC_WORD"}
# Concept.kt and Lexicon.kt: all occurrences are concepts
for f in ["text/Concept.kt", "text/Lexicon.kt", "calc/Calculator.kt"]:
    p = base / f; s = p.read_text(encoding="utf-8")
    for a, b in ren.items():
        s = re.sub(r"\b%s\b" % a, b, s)
    p.write_text(s, encoding="utf-8")
# Matchers.kt: concept usages appear inside has(...)/hasAny(...)/hasAll(...)/setOf(...) in the assistant matcher
p = base / "intent/Matchers.kt"; s = p.read_text(encoding="utf-8")
def fix_calls(m):
    inner = m.group(2)
    for a, b in ren.items():
        inner = re.sub(r"\b%s\b" % a, b, inner)
    return m.group(1) + inner + ")"
s = re.sub(r"(\b(?:has|hasAny|hasAll|hasAllOf)\()([^()]*)\)", fix_calls, s)
s = s.replace("private val conversational = setOf(GREETING, THANKS,", "private val conversational = setOf(GREET_WORD, THANKS_WORD,")
p.write_text(s, encoding="utf-8")
print("done")
for line_no, line in enumerate(s.splitlines(), 1):
    if any(x in line for x in ["GREET_WORD","THANKS_WORD","HELP_WORD","IDENTITY_Q","CALC_WORD"]):
        print(line_no, line.strip()[:140])
