# Bug: direct constructors refused characters outside the basic plane

- Fix / issue: the commit that adds this file; found while testing SirixDB against Brackit 1.0-alpha11
- Symptom: an emoji or any other character above U+FFFF in an element, attribute, comment, processing instruction,
  CDATA section or pragma was a syntax error, as was such a letter in a name. `'&#x10FFFF;'` raised XQST0090.
- Specification: XML 1.0 [2] Char (U+10000 to U+10FFFF) and [4] NameStartChar (U+10000 to U+EFFFF), which XQuery 3.1
  §3.9.1 and §3.9.2 use for direct constructors and A.2.1 for names
- Trigger: any character that Java stores as a pair of surrogates
- Root cause: the scanner looked at one `char` at a time, and a single surrogate is no XML character. `XMLChar.isChar`
  ended at U+EFFFF, the end of the name characters.
- Why tests missed it: string literals do not check their characters, and no test had such a character elsewhere.
- Regression test: `SupplementaryCharacterTest` (seed 20270106); 9 of 13 cases failed before the change, all pass
  after it. Unpaired surrogates are still refused.
- Lesson: scan code points, not chars ([Lessons](../LESSONS.md)).
