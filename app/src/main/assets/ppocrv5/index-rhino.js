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

module.exports = function (plugin) {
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

    function PaddleOcr(options) {
        this.javaObject = plugin.create();
        if (shouldInitExplicitly(options)) {
            const args = normalizeInitArgs(options);
            this.init(args[0], args[1], args[2]);
        }
    }

    PaddleOcr.prototype.init = function (modelPath, modelName, keysName) {
        return this.javaObject.init(modelPath, modelName, keysName);
    };

    PaddleOcr.prototype.release = function () {
        return this.javaObject.release();
    };

    PaddleOcr.prototype.detect = function (img, options) {
        options = Object.assign({}, defaultOptions, options);
        const bitmap = typeof img.getBitmap === "function" ? img.getBitmap() : (img.bitmap || img);
        const region = Array.isArray(options.region) ? options.region : [];
        const result = [];
        const res = this.javaObject.detect(
            bitmap,
            region,
            !!options.scaleUp,
            Number(options.maxSideLen || 0),
            Number(options.padding || 0),
            Number(options.boxScoreThresh || 0),
            Number(options.boxThresh || 0),
            Number(options.unClipRatio || 0),
            !!options.doCls,
            !!options.mostCls
        );
        res.forEach(function (item) {
            result.push(item);
        });
        return result;
    };

    PaddleOcr.prototype.ocr = PaddleOcr.prototype.detect;

    PaddleOcr.create = function (options) {
        return new PaddleOcr(options);
    };

    const root = getRoot();
    root.$ocr = root.$ocr || {};
    root.$ocr.createPPocrV5 = function (options) {
        return new PaddleOcr(options);
    };
    if (typeof root.$ocr.create !== "function") {
        root.$ocr.create = root.$ocr.createPPocrV5;
    }

    return PaddleOcr;
};
