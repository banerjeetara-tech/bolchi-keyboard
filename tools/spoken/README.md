# How assets/spoken.txt is made

English words as the Bengali speech engine writes them -> the English word. Needs the Python packages
`cmudict`, `wordfreq`, `scikit-learn`; the Debian packages `wamerican` / `wbritish`; and the Dakshina Bengali lexicon (paths at the top of `lexeval.py`).

1. `build.py` : CMU phones + spelling -> likely Bengali spellings as sound keys (`gen.py`, `canon.py`; `canon.key` must equal `SpokenEnglish.key`).
2. `cand.py`, `clf.py` : every word of the Bengali word list that such a key would change, with how English-looking it is.
3. `decide.py` : which of them are English. `lists.py` holds the hand-checked lists: `NO` = real Bengali words, `YES` = English words, `EXACT` = homophones.
4. `old2.py`, `emit.py` : writes the asset (`extra.py` = exact spellings by hand: abbreviations, office words, brands).
5. `check.py`, `wikit.py` : the tests (human-labelled words; real Bengali sentences).

A Bengali word turned English: add it to `NO`. An English word still in Bengali letters: add its spelling to `extra.py`. For one quick word, a line in `spoken.txt`
at its sorted place (UTF-8 byte order of the first column) is enough.
