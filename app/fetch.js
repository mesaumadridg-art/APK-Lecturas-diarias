const https = require('https');
https.get('https://bible.usccb.org/es/bible/lecturas/060526.cfm', (res) => {
  let data = '';
  res.on('data', (chunk) => data += chunk);
  res.on('end', () => console.log(data));
});
