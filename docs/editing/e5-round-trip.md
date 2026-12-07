# Compose Rich Editor 1.2.1: Markdown round trip

43 of 56 cases are unchanged.

| Case | Same | Input | Output | Shown in the editor |
|---|---|---|---|---|
| `plain sentence` | yes | `The mitochondria is the powerhouse of the cell.` | `The mitochondria is the powerhouse of the cell.` | `The mitochondria is the powerhouse of the cell.` |
| `bold` | yes | `What do **mitochondria** make?` | `What do **mitochondria** make?` | `What do mitochondria make?` |
| `italic with *` | yes | `*ATP*, via oxidative phosphorylation` | `*ATP*, via oxidative phosphorylation` | `ATP, via oxidative phosphorylation` |
| `italic with _` | **no** | `_ATP_, via oxidative phosphorylation` | `*ATP*, via oxidative phosphorylation` | `ATP, via oxidative phosphorylation` |
| `bold with __` | **no** | `__ATP__ is made` | `**ATP** is made` | `ATP is made` |
| `code span` | yes | `Call ˋfoldˋ on the list` | `Call ˋfoldˋ on the list` | `Call fold on the list` |
| `code span with $` | yes | `In the shell, ˋecho $HOMEˋ prints it` | `In the shell, ˋecho $HOMEˋ prints it` | `In the shell, echo $HOME prints it` |
| `entities` | yes | `2 < 3 & done > 1` | `2 < 3 & done > 1` | `2 < 3 & done > 1` |
| `two paragraphs` | yes | `First paragraph.⏎⏎Second paragraph.` | `First paragraph.⏎⏎Second paragraph.` | `First paragraph.  Second paragraph.` |
| `soft line break` | yes | `Line one⏎line two` | `Line one⏎line two` | `Line one line two` |
| `hard line break` | **no** | `Line one  ⏎line two` | `Line one⏎line two` | `Line one line two` |
| `trailing newline` | yes | `Text⏎` | `Text⏎` | `Text ` |
| `bullets with -` | yes | `- one⏎- two⏎- three` | `- one⏎- two⏎- three` | `• one • two • three` |
| `bullets with *` | **no** | `* one⏎* two` | `- one⏎- two` | `• one • two` |
| `ordered list` | yes | `1. Prophase⏎2. Metaphase` | `1. Prophase⏎2. Metaphase` | `1. Prophase 2. Metaphase` |
| `nested list` | **no** | `- one⏎  - inner⏎- two` | `- one⏎    - inner⏎- two` | `• one ◦ inner • two` |
| `heading` | yes | `# Title⏎⏎Body` | `# Title⏎⏎Body` | `Title  Body` |
| `quote` | **no** | `> A quote` | `A quote` | `A quote` |
| `fenced code` | **no** | `ˋˋˋ⏎val x = 1⏎ˋˋˋ` | `val x = 1⏎` | `val x = 1 ` |
| `link` | yes | `[Mnemo](https://example.com)` | `[Mnemo](https://example.com)` | `Mnemo` |
| `escaped star` | **no** | `2 \* 3 = 6` | `2 \ *3 = 6` | `2 \ *3 = 6` |
| `cloze` | yes | `{{c1::Mitochondria}} make ATP.` | `{{c1::Mitochondria}} make ATP.` | `{{c1::Mitochondria}} make ATP.` |
| `cloze with hint` | yes | `{{c1::Mitochondria}} make {{c2::ATP::energy molecule}}.` | `{{c1::Mitochondria}} make {{c2::ATP::energy molecule}}.` | `{{c1::Mitochondria}} make {{c2::ATP::energy molecule}}.` |
| `cloze with bold inside` | yes | `{{c1::**ATP** and \(x\)}} are made` | `{{c1::**ATP** and \(x\)}} are made` | `{{c1::ATP and \(x\)}} are made` |
| `nested cloze` | yes | `{{c1::outer {{c2::inner}} text}}` | `{{c1::outer {{c2::inner}} text}}` | `{{c1::outer {{c2::inner}} text}}` |
| `inline \(…\)` | yes | `Energy: \(E = mc^2\)` | `Energy: \(E = mc^2\)` | `Energy: \(E = mc^2\)` |
| `display \[…\]` | yes | `\[\int_a^b f(x)\,dx\]` | `\[\int_a^b f(x)\,dx\]` | `\[\int_a^b f(x)\,dx\]` |
| `display $$…$$` | **no** | `$$\sum_{i=1}^{n} i$$` | `$$\sum*{i=1}^{n} i$$` | `$$\sum*{i=1}^{n} i$$` |
| `inline $…$` | **no** | `Energy: $E = mc^2$` | `Energy: E = mc^2` | `Energy: E = mc^2` |
| `escaped dollar` | yes | `It costs \$5` | `It costs \$5` | `It costs \$5` |
| `prices` | **no** | `$5 and $10` | `5 and 10` | `5 and 10` |
| `subscript underscores` | yes | `\(a_1 + a_2\)` | `\(a_1 + a_2\)` | `\(a_1 + a_2\)` |
| `math with stars` | **no** | `\(a * b * c\)` | `\(a *b* c\)` | `\(a b c\)` |
| `image` | yes | `![](media:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f)` | `![](media:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f)` | `�` |
| `image after text` | yes | `A cell:⏎![](media:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f)` | `A cell:⏎![](media:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f)` | `A cell: �` |
| `sound` | yes | `konnichiwa [sound:media:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f]` | `konnichiwa [sound:media:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f]` | `konnichiwa [sound:media:3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f3f]` |
| `sample fraction_line_end` | yes | `Here it is in a sentence: \(\frac{a}{b}\), and the text goes on.⏎⏎At the end of the card: \(\frac{a}{b}\)` | `Here it is in a sentence: \(\frac{a}{b}\), and the text goes on.⏎⏎At the end of the card: \(\frac{a}{b}\)` | `Here it is in a sentence: \(\frac{a}{b}\), and the text goes on.  At the end of the card: \(\frac{a}{b}\)` |
| `sample integral` | yes | `Here it is in a sentence: \(\int_a^b f(x)\,dx\), and the text goes on.⏎⏎At the end of the card: \(\int_a^b f(x)\,dx\)` | `Here it is in a sentence: \(\int_a^b f(x)\,dx\), and the text goes on.⏎⏎At the end of the card: \(\int_a^b f(x)\,dx\)` | `Here it is in a sentence: \(\int_a^b f(x)\,dx\), and the text goes on.  At the end of the card: \(\int_a^b f(x)\,dx\)` |
| `sample pmatrix` | yes | `Here it is on a line of its own:⏎⏎\[\begin{pmatrix} a & b \\ c & d \\ e & f \end{pmatrix}\]⏎⏎The text goes on below it.` | `Here it is on a line of its own:⏎⏎\[\begin{pmatrix} a & b \\ c & d \\ e & f \end{pmatrix}\]⏎⏎The text goes on below it.` | `Here it is on a line of its own:  \[\begin{pmatrix} a & b \\ c & d \\ e & f \end{pmatrix}\]  The text goes on below it.` |
| `sample underbrace` | **no** | `Here it is in a sentence: \(\underbrace{1 + 2 + \cdots + n}_{n \text{ terms}}\), and the text goes on.⏎⏎At the end of the card: \(\underbrace{1 + 2 + \cdots + n}_{n \text{ terms}}\)` | `Here it is in a sentence: \(\underbrace{1 + 2 + \cdots + n}*{n \text{ terms}}\), and the text goes on.⏎⏎At the end of the card: \(\underbrace{1 + 2 + \cdots + n}*{n \text{ terms}}\)` | `Here it is in a sentence: \(\underbrace{1 + 2 + \cdots + n}*{n \text{ terms}}\), and the text goes on.  At the end of the card: \(\underbrace{1 + 2 + \cdots + n}*{n \text{ terms}}\)` |
| `sample descender` | yes | `Here it is in a sentence: \(g_y\), and the text goes on.⏎⏎At the end of the card: \(g_y\)` | `Here it is in a sentence: \(g_y\), and the text goes on.⏎⏎At the end of the card: \(g_y\)` | `Here it is in a sentence: \(g_y\), and the text goes on.  At the end of the card: \(g_y\)` |
| `anki modern-0` | yes | `What do **mitochondria** make?` | `What do **mitochondria** make?` | `What do mitochondria make?` |
| `anki modern-1` | yes | `*ATP*, via oxidative phosphorylation⏎2 < 3 & done` | `*ATP*, via oxidative phosphorylation⏎2 < 3 & done` | `ATP, via oxidative phosphorylation 2 < 3 & done` |
| `anki modern-2` | yes | `A cell:⏎![](media:00000000000000000000000000000000000000000000000000000000c93da39d)` | `A cell:⏎![](media:00000000000000000000000000000000000000000000000000000000c93da39d)` | `A cell: �` |
| `anki modern-3` | yes | `Eukaryotic` | `Eukaryotic` | `Eukaryotic` |
| `anki modern-4` | yes | `Mass-energy equivalence` | `Mass-energy equivalence` | `Mass-energy equivalence` |
| `anki modern-5` | yes | `\(E = mc^2\)` | `\(E = mc^2\)` | `\(E = mc^2\)` |
| `anki modern-6` | yes | `Steps of mitosis` | `Steps of mitosis` | `Steps of mitosis` |
| `anki modern-7` | yes | `1. Prophase⏎2. Metaphase⏎⏎- ˋxˋ stays` | `1. Prophase⏎2. Metaphase⏎⏎- ˋxˋ stays` | `1. Prophase 2. Metaphase  • x stays` |
| `anki modern-8` | yes | `猫` | `猫` | `猫` |
| `anki modern-9` | yes | `cat` | `cat` | `cat` |
| `anki modern-10` | yes | `{{c1::Mitochondria}} make {{c2::ATP::energy molecule}}.` | `{{c1::Mitochondria}} make {{c2::ATP::energy molecule}}.` | `{{c1::Mitochondria}} make {{c2::ATP::energy molecule}}.` |
| `anki modern-11` | yes | `Extra **context**` | `Extra **context**` | `Extra context` |
| `anki modern-12` | yes | `こんにちは` | `こんにちは` | `こんにちは` |
| `anki modern-13` | yes | `konnichiwa [sound:media:000000000000000000000000000000000000000000000000000000005a19fa4b]` | `konnichiwa [sound:media:000000000000000000000000000000000000000000000000000000005a19fa4b]` | `konnichiwa [sound:media:000000000000000000000000000000000000000000000000000000005a19fa4b]` |
| `anki modern-14` | yes | `hello` | `hello` | `hello` |
