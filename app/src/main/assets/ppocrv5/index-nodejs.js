module.exports = function (plugin) {
    const promise = require("lang").promise;
    require("rhino").install();

    function getRoot() {
        if (typeof globalThis !== "undefined") {
            return globalThis;
        }
        if (typeof global !== "undefined") {
            return global;
        }
        return this;
    }

    function normalizeInitArgs(options) {
        const opts = options || {};
        const modelPath = opts.models == null || opts.models === "" ? "default" : String(opts.models);
        const keysName = opts.labelsFile == null || opts.labelsFile === "" ? "ppocrv5_dict.txt" : String(opts.labelsFile);
        return [modelPath, "v5", keysName];
    }

    function shouldInitExplicitly(options) {
        if (!options) {
            return false;
        }
        const opts = options || {};
        const modelPath = opts.models == null || opts.models === "" ? "default" : String(opts.models);
        const keysName = opts.labelsFile == null || opts.labelsFile === "" ? "ppocrv5_dict.txt" : String(opts.labelsFile);
        return modelPath !== "default" || keysName !== "ppocrv5_dict.txt";
    }

    const defaultOptions = {
        region: [],
        scaleUp: false,
        maxSideLen: 960,
        padding: 0,
        boxScoreThresh: 0.6,
        boxThresh: 0.3,
        unClipRatio: 1.5,
        doCls: true,
        mostCls: false
    };

    class PaddleOcr {
        constructor(options) {
            this.javaObject = plugin.create();
            this.initPromise = null;
            if (shouldInitExplicitly(options)) {
                const args = normalizeInitArgs(options);
                this.initPromise = this.init(args[0], args[1], args[2]);
            }
        }

        init(modelPath, modelName, keysName) {
            this.initPromise = promise((resolve, reject) => {
                try {
                    resolve(this.javaObject.init(modelPath, modelName, keysName));
                } catch (e) {
                    reject(e);
                }
            });
            return this.initPromise;
        }

        detect(img, options) {
            const pendingInit = this.initPromise || Promise.resolve();
            return pendingInit.then(() => promise((resolve, reject) => {
                try {
                    const merged = {
                        ...defaultOptions,
                        ...options
                    };
                    const bitmap = typeof img.toBitmap === "function" ? img.toBitmap() : img;
                    const result = [];
                    const res = this.javaObject.detect(
                        bitmap,
                        Array.isArray(merged.region) ? merged.region : [],
                        !!merged.scaleUp,
                        Number(merged.maxSideLen || 0),
                        Number(merged.padding || 0),
                        Number(merged.boxScoreThresh || 0),
                        Number(merged.boxThresh || 0),
                        Number(merged.unClipRatio || 0),
                        !!merged.doCls,
                        !!merged.mostCls
                    );
                    res.forEach((item) => result.push(item));
                    resolve(result);
                } catch (e) {
                    reject(e);
                }
            }));
        }

        ocr(img, options) {
            return this.detect(img, options);
        }

        release() {
            this.javaObject.release();
        }
    }

    PaddleOcr.create = function (options) {
        const instance = new PaddleOcr(options);
        return instance.initPromise ? instance.initPromise.then(() => instance) : Promise.resolve(instance);
    };

    const root = getRoot();
    root.$ocr = root.$ocr || {};
    root.$ocr.createPPocrV5 = function (options) {
        return PaddleOcr.create(options);
    };
    if (typeof root.$ocr.create !== "function") {
        root.$ocr.create = root.$ocr.createPPocrV5;
    }

    return PaddleOcr;
};
