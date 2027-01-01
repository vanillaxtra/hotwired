// Keeps one player online so join-state bugs show up. Usage: node bot.js <port>
const mineflayer = require('C:/Users/Admin/Documents/servers/claude/_bots/node_modules/mineflayer');

function join() {
  const bot = mineflayer.createBot({ host: '127.0.0.1', port: Number(process.argv[2]), username: 'Tester', auth: 'offline', version: '1.21.11' });
  bot.on('error', () => {});
  bot.on('resourcePack', () => bot.acceptResourcePack());
  bot.once('end', () => setTimeout(join, 3000));
}
process.on('uncaughtException', () => {});
join();
