import re
for root in ['php-src-php-7.4.33','b32/php-src-php-7.4.33']:
    for f in ['main/network.c','sapi/cli/php_cli_server.c']:
        p=root+'/'+f; s=open(p,encoding='latin-1').read()
        new,n=re.subn(r'(?<![A-Za-z0-9_>.])accept\((?=\w)', 'android_accept(', s)
        if n:
            shim='#include <sys/syscall.h>\n#include <unistd.h>\n/* Android interdit accept : utiliser accept4 */\n#define android_accept(a,b,c) ((int)syscall(SYS_accept4,(a),(b),(c),0))\n'
            i=new.index('#include'); new=new[:i]+shim+new[i:]
            open(p,'w',encoding='latin-1').write(new)
        print(p,n)
