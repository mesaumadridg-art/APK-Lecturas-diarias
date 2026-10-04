val fs = require('fs');
const jsdom = require("jsdom");
const { JSDOM } = jsdom;

const html = fs.readFileSync('./app/fetch.html', 'utf8');
const dom = new JSDOM(html);
const doc = dom.window.document;

const contentBody = doc.querySelectorAll('.b-verse .innerblock .content-body')[1]; // psalm
if (contentBody) {
    contentBody.querySelectorAll('strong, b').forEach(s => {
        s.textContent = "**" + s.textContent + "**";
    });
    contentBody.querySelectorAll('br').forEach(br => {
        br.insertAdjacentText('afterend', '___BR___');
    });
    contentBody.querySelectorAll('p').forEach(p => {
        p.insertAdjacentText('afterbegin', '___P___');
    });
    let text = contentBody.textContent;
    // JS equivalent of Jsoup .text() would compress spaces, but textContent doesn't.
    // Let's just mock Jsoup's .text()
    text = text.replace(/\s+/g, ' '); 
    console.log(text.replace(/___BR___/g, '\n').replace(/___P___/g, '\n\n').trim());
}
