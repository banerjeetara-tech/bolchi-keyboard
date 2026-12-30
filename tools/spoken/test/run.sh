unset JAVA_TOOL_OPTIONS; cd /home/claude/bench; J=/home/claude/bolchi-keyboard/app/src/main/java/com/tara/bolchi
[ "$1" = build ] && { javac -encoding UTF-8 -nowarn -d out $J/Words.java $J/Translit.java $J/SpokenEnglish.java src/*.java 2>&1 | grep -v "^Note"; exit; }
java -Dfile.encoding=UTF-8 -cp out com.tara.bolchi.T "$@"
