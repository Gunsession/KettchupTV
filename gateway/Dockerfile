FROM node:20-alpine
WORKDIR /app
COPY package.json ./
COPY server.js devices.js admin.js stats.js social.js presence.js party.js extras.js turn.js ./
ENV PORT=8080 DATA_DIR=/data
VOLUME /data
EXPOSE 8080
USER node
CMD ["node", "server.js"]
