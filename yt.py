from playwright.sync_api import sync_playwright
O='https://com.boristream.app'
def pag(i,extra): return f"""<!DOCTYPE html><html><head><meta name=referrer content=strict-origin-when-cross-origin></head><body><div id=p></div><script>window.r=[];
function onYouTubeIframeAPIReady(){{new YT.Player('p',{{width:640,height:360,videoId:'{i}',playerVars:{{autoplay:1,mute:1,controls:0,playsinline:1{extra}}},events:{{onReady:e=>{{r.push('ready');e.target.playVideo()}},onStateChange:e=>r.push('st'+e.data),onError:e=>r.push('ERR'+e.data)}}}})}}</script><script src=https://www.youtube.com/iframe_api></script></body></html>"""
with sync_playwright() as p:
    b=p.chromium.launch(channel='chrome',args=['--autoplay-policy=no-user-gesture-required']); 
    for i in ('M7lc1UVf-VE','aqz-KE-bpKQ','8ugaeA-nMTc','YoHD9XEInc0'):
        for ex in ('',f",origin:'{O}',widget_referrer:'{O}'"):
            c=b.new_context();g=c.new_page();g.route(O+'/**',lambda r:r.fulfill(content_type='text/html',body=pag(i,ex)));g.goto(O+'/');g.wait_for_timeout(9000)
            f=[x for x in g.frames if 'embed' in x.url];t=''
            try:t=f[0].locator('.ytp-error,.html5-video-player').first.inner_text()[:160].replace('\n',' / ') if f else 'sin marco'
            except Exception as e:t=str(e)[:80]
            print('YT',i,bool(ex),g.evaluate('window.r'),'|',t,flush=True);c.close()
