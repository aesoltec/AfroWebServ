function hexMD5(s){var k=[],i,x=[],n=s.length,a=1732584193,b=-271733879,c=~a,d=~b;for(i=0;i<64;i++)k[i]=Math.floor(Math.abs(Math.sin(i+1))*4294967296)|0;
var r=[7,12,17,22,5,9,14,20,4,11,16,23,6,10,15,21],w=((n+8>>6)+1)*16;for(i=0;i<w;i++)x[i]=0;for(i=0;i<n;i++)x[i>>2]|=(s.charCodeAt(i)&255)<<(i%4*8);x[n>>2]|=128<<(n%4*8);x[w-2]=n*8;
for(var o=0;o<w;o+=16){var A=a,B=b,C=c,D=d;for(i=0;i<64;i++){var f,g;if(i<16){f=B&C|~B&D;g=i}else if(i<32){f=D&B|~D&C;g=(5*i+1)%16}else if(i<48){f=B^C^D;g=(3*i+5)%16}else{f=C^(B|~D);g=7*i%16}var t=D;D=C;C=B;var q=A+f+k[i]+x[o+g]|0,e=r[(i>>4)*4+i%4];B=B+(q<<e|q>>>32-e)|0;A=t}a=a+A|0;b=b+B|0;c=c+C|0;d=d+D|0}
return [a,b,c,d].map(function(v){var h='';for(var j=0;j<4;j++)h+=('0'+(v>>>j*8&255).toString(16)).slice(-2);return h}).join('')}
