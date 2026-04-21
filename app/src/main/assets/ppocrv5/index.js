module.exports = function (plugin) {
    this.runEngine = global.$java ? "nodejs" : "rhino";
    if (this.runEngine === "nodejs") {
        return require("./index-nodejs")(plugin);
    }
    return require("./index-rhino")(plugin);
};

