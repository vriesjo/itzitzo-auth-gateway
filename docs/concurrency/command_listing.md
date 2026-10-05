### 1) Check JFR recording status
jcmd 12681 JFR.check

### 2) Force-dump current recording to file (while app is still running)
jcmd 12681 JFR.dump name=1 filename=/Users/vriesjo/Development/Home/itzitzo/itzitzo-auth-gateway/pinning.jfr

### 3) Verify file is non-empty
ls -lh /Users/vriesjo/Development/Home/itzitzo/itzitzo-auth-gateway/pinning.jfr

### 4) Capture full thread dump (look for VirtualThread vs NioEventLoop)
jcmd 12681 Thread.print > /Users/vriesjo/Development/Home/itzitzo/itzitzo-auth-gateway/thread-dump-12681.txt

### 5) Quick grep for virtual-thread and event-loop lines
grep -E "VirtualThread|NioEventLoop" /Users/vriesjo/Development/Home/itzitzo/itzitzo-auth-gateway/thread-dump-12681.txt | head -n 80

### 6) Search the thread dump for virtual-thread headers and DB-related stack frames
grep -nE 'VirtualThread\[#|Users|jooq|postgresql|Hikari|Jdbc|PreparedStatement|DSLContext' \
/Users/vriesjo/Development/Home/itzitzo/itzitzo-auth-gateway/thread-dump-12681.txt | head -n 200

### 7) Also show surrounding context for each hit (better for mapping frame -> owning thread)
grep -nE -C 6 'VirtualThread\[#|Users|jooq|postgresql|Hikari|Jdbc|PreparedStatement|DSLContext' \
/Users/vriesjo/Development/Home/itzitzo/itzitzo-auth-gateway/thread-dump-12681.txt | head -n 400


### 8) Optional: JVM flags + command line sanity check
jcmd 12681 VM.command_line
jcmd 12681 VM.flags

### 9) jq to parse JFR JSON output (if needed)
jq -r '[.. | objects | select(has("name") and has("stack"))][] | select(([.name] + .stack | join(" ")) | test("virtual|signup|register|usercontroller|userservice|jooq|postgres|jdbc|hikariproxy|preparedstatement|gateway"; "i")) | .name + "\n" + (.stack | join("\n")) + "\n"' threads_4.json
