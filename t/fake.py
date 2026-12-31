import json,base64,socket,os,time
from cryptography.hazmat.primitives.ciphers import Cipher,algorithms,modes
G=b"a3K8Bx%2r8Y7#xDh";K=b"ABCDEFGH12345678"
def E(k,o):
    d=json.dumps(o).encode();n=16-len(d)%16;c=Cipher(algorithms.AES(k),modes.ECB()).encryptor();return base64.b64encode(c.update(d+bytes([n])*n)).decode()
def D(k,p):
    x=Cipher(algorithms.AES(k),modes.ECB()).decryptor().update(base64.b64decode(p));return json.loads(x[:x.rindex(b"}")+1])
st={"Pow":1,"Dmod":2,"Dwet":7,"DwatSen":62,"WdSpd":5,"DwatFul":0,"Dfltr":0,"AllErr":0,"TemSen":61,"Lig":1,"SwUpDn":0,"Health":0,"Quiet":0,"ChildLock":0,"PM2P5":1}
if os.path.exists("/tmp/set"):st.update(json.load(open("/tmp/set")));os.remove("/tmp/set")
s=socket.socket(socket.AF_INET,socket.SOCK_DGRAM);s.bind(("0.0.0.0",7000))
while 1:
    d,a=s.recvfrom(8192);m=json.loads(d)
    if os.path.exists("/tmp/set"):st.update(json.load(open("/tmp/set")));os.remove("/tmp/set")
    k=G
    if m["t"]=="scan":o={"t":"dev","mac":"aabbcc112233","mid":"13805","ver":"V1.2.1"}
    else:
        r=None
        for k in(G,K):
            try:r=D(k,m["pack"]);break
            except Exception:pass
        if not r:continue
        if r["t"]=="bind":o={"t":"bindok","mac":"aabbcc112233","key":K.decode(),"r":200}
        elif r["t"]=="cmd":st.update(zip(r["opt"],r["p"]));print("CMD",r["opt"],r["p"],flush=True);o={"t":"res","r":200,"opt":r["opt"],"p":r["p"]}
        else:o={"t":"dat","cols":r["cols"],"dat":[st[c] for c in r["cols"]],"r":200}
    s.sendto(json.dumps({"t":"pack","i":0,"uid":0,"cid":"aabbcc112233","pack":E(k,o)}).encode(),a)
