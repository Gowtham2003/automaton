// Generated from core-js 3.52.0 (MIT, see licenses/core-js-MIT.txt). Don't edit. To make it again:
// cd tools/web-apis && npm ci --ignore-scripts && node build.mjs
// core-js replaces this to make its functions look built in, so it is put back
{
const toString = Function.prototype.toString;
/**
 * core-js 3.52.0
 * © 2013–2025 Denis Pushkarev (zloirock.ru), 2025–2026 CoreJS Company (core-js.io). All rights reserved.
 * license: https://github.com/zloirock/core-js/blob/v3.52.0/LICENSE
 * source: https://github.com/zloirock/core-js
 */
!function (undefined) { 'use strict'; /******/ (function(modules) { // webpackBootstrap
/******/ 	// The module cache
/******/ 	var installedModules = {};
/******/
/******/ 	// The require function
/******/ 	var __webpack_require__ = function (moduleId) {
/******/
/******/ 		// Check if module is in cache
/******/ 		if(installedModules[moduleId]) {
/******/ 			return installedModules[moduleId].exports;
/******/ 		}
/******/ 		// Create a new module (and put it into the cache)
/******/ 		var module = installedModules[moduleId] = {
/******/ 			i: moduleId,
/******/ 			l: false,
/******/ 			exports: {}
/******/ 		};
/******/
/******/ 		// Execute the module function
/******/ 		modules[moduleId].call(module.exports, module, module.exports, __webpack_require__);
/******/
/******/ 		// Flag the module as loaded
/******/ 		module.l = true;
/******/
/******/ 		// Return the exports of the module
/******/ 		return module.exports;
/******/ 	}
/******/
/******/
/******/ 	// expose the modules object (__webpack_modules__)
/******/ 	__webpack_require__.m = modules;
/******/
/******/ 	// expose the module cache
/******/ 	__webpack_require__.c = installedModules;
/******/
/******/ 	// define getter function for harmony exports
/******/ 	__webpack_require__.d = function(exports, name, getter) {
/******/ 		if(!__webpack_require__.o(exports, name)) {
/******/ 			Object.defineProperty(exports, name, { enumerable: true, get: getter });
/******/ 		}
/******/ 	};
/******/
/******/ 	// define __esModule on exports
/******/ 	__webpack_require__.r = function(exports) {
/******/ 		if(typeof Symbol !== 'undefined' && Symbol.toStringTag) {
/******/ 			Object.defineProperty(exports, Symbol.toStringTag, { value: 'Module' });
/******/ 		}
/******/ 		Object.defineProperty(exports, '__esModule', { value: true });
/******/ 	};
/******/
/******/ 	// create a fake namespace object
/******/ 	// mode & 1: value is a module id, require it
/******/ 	// mode & 2: merge all properties of value into the ns
/******/ 	// mode & 4: return value when already ns object
/******/ 	// mode & 8|1: behave like require
/******/ 	__webpack_require__.t = function(value, mode) {
/******/ 		if(mode & 1) value = __webpack_require__(value);
/******/ 		if(mode & 8) return value;
/******/ 		if((mode & 4) && typeof value === 'object' && value && value.__esModule) return value;
/******/ 		var ns = Object.create(null);
/******/ 		__webpack_require__.r(ns);
/******/ 		Object.defineProperty(ns, 'default', { enumerable: true, value: value });
/******/ 		if(mode & 2 && typeof value != 'string') for(var key in value) __webpack_require__.d(ns, key, function(key) { return value[key]; }.bind(null, key));
/******/ 		return ns;
/******/ 	};
/******/
/******/ 	// getDefaultExport function for compatibility with non-harmony modules
/******/ 	__webpack_require__.n = function(module) {
/******/ 		var getter = module && module.__esModule ?
/******/ 			function getDefault() { return module['default']; } :
/******/ 			function getModuleExports() { return module; };
/******/ 		__webpack_require__.d(getter, 'a', getter);
/******/ 		return getter;
/******/ 	};
/******/
/******/ 	// Object.prototype.hasOwnProperty.call
/******/ 	__webpack_require__.o = function(object, property) { return Object.prototype.hasOwnProperty.call(object, property); };
/******/
/******/ 	// __webpack_public_path__
/******/ 	__webpack_require__.p = "";
/******/
/******/
/******/ 	// Load entry module and return exports
/******/ 	return __webpack_require__(__webpack_require__.s = 0);
/******/ })
/************************************************************************/
/******/ ([
/* 0 */
/***/ (function(module, exports, __webpack_require__) {

__webpack_require__(1);
__webpack_require__(73);
__webpack_require__(74);
__webpack_require__(95);
__webpack_require__(140);
__webpack_require__(141);
__webpack_require__(142);
__webpack_require__(143);
__webpack_require__(144);
__webpack_require__(145);
module.exports = __webpack_require__(146);


/***/ }),
/* 1 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $ = __webpack_require__(2);
var globalThis = __webpack_require__(3);
var getBuiltIn = __webpack_require__(23);
var uncurryThis = __webpack_require__(18);
var call = __webpack_require__(7);
var fails = __webpack_require__(6);
var toString = __webpack_require__(70);
var validateArgumentsLength = __webpack_require__(71);
var c2i = __webpack_require__(72).c2i;

var disallowed = /[^\d+/a-z]/i;
var whitespaces = /[\t\n\f\r ]+/g;
var finalEq = /[=]{1,2}$/;

var $atob = getBuiltIn('atob');
var $Array = Array;
var fromCharCode = String.fromCharCode;
var charAt = uncurryThis(''.charAt);
var replace = uncurryThis(''.replace);
var join = uncurryThis([].join);
var exec = uncurryThis(disallowed.exec);

var BASIC = !!$atob && !fails(function () {
  return $atob('aGk=') !== 'hi';
});

var NO_SPACES_IGNORE = BASIC && fails(function () {
  return $atob(' ') !== '';
});

// The vertical tab is ignored as a whitespace in Safari < 14
var VERTICAL_TAB_IGNORE = BASIC && !fails(function () {
  $atob('\u000B');
});

// Incorrect error in Deno < 1.7 / Bun < 0.5.9 / Hermes
var INCORRECT_ENCODING = BASIC && fails(function () {
  try {
    $atob('a');
  } catch (error) {
    return error.name !== 'InvalidCharacterError';
  }
  return true;
});

// Incorrect padding is accepted in NodeJS < 18.11
var INCORRECT_PADDING = BASIC && (!fails(function () {
  $atob('ab=c');
}) || !fails(function () {
  $atob('YQ=');
}));

var NO_ARG_RECEIVING_CHECK = BASIC && fails(function () {
  try {
    $atob();
  } catch (error) {
    return !(error instanceof TypeError);
  }
  return true;
});

var WRONG_ARITY = BASIC && $atob.length !== 1;

var CORRECT_DECODING = BASIC && !NO_SPACES_IGNORE && !VERTICAL_TAB_IGNORE && !INCORRECT_ENCODING && !INCORRECT_PADDING;

var FORCED = !CORRECT_DECODING || NO_ARG_RECEIVING_CHECK || WRONG_ARITY;

// `atob` method
// https://html.spec.whatwg.org/multipage/webappapis.html#dom-atob
$({ global: true, bind: true, enumerable: true, forced: FORCED }, {
  atob: function atob(data) {
    validateArgumentsLength(arguments.length, 1);
    // `webpack` dev server bug on IE global methods - use call(fn, global, ...)
    if (CORRECT_DECODING) return call($atob, globalThis, data);
    var string = replace(toString(data), whitespaces, '');
    var position = 0;
    var bc = 0;
    var length, chr, bs;
    if (!(string.length & 3)) {
      string = replace(string, finalEq, '');
    }
    length = string.length;
    var lenmod = length & 3;
    if (lenmod === 1 || exec(disallowed, string)) {
      throw new (getBuiltIn('DOMException'))('The string is not correctly encoded', 'InvalidCharacterError');
    }
    // (length >> 2) is equivalent for length / 4 floored; * 3 then multiplies the
    // number of bytes for full quanta
    // lenmod is length % 4; if there's 2 or 3 bytes it's 1 or 2 bytes of extra output
    // respectively, so -1, however use a ternary to ensure 0 does not get -1 onto length
    var output = new $Array((length >> 2) * 3 + (lenmod ? lenmod - 1 : 0));
    var outputIndex = 0;
    while (position < length) {
      chr = charAt(string, position++);
      bs = bc & 3 ? (bs << 6) + c2i[chr] : c2i[chr];
      if (bc++ & 3) output[outputIndex++] = fromCharCode(255 & bs >> (-2 * bc & 6));
    }
    return join(output, '');
  }
});


/***/ }),
/* 2 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var globalThis = __webpack_require__(3);
var getOwnPropertyDescriptor = __webpack_require__(4).f;
var createNonEnumerableProperty = __webpack_require__(43);
var defineBuiltIn = __webpack_require__(47);
var defineGlobalProperty = __webpack_require__(28);
var copyConstructorProperties = __webpack_require__(55);
var isForced = __webpack_require__(69);
var isObject = __webpack_require__(13);

/*
  options.target          - name of the target object
  options.global          - target is the global object
  options.stat            - export as static methods of target
  options.proto           - export as prototype methods of target
  options.real            - real prototype method for the `pure` version
  options.forced          - export even if the native feature is available
  options.bind            - bind methods to the target, required for the `pure` version
  options.wrap            - wrap constructors to preventing global pollution, required for the `pure` version
  options.constructor     - the export is a constructor with a non-writable .prototype, otherwise .prototype is set to undefined
  options.unsafe          - use the simple assignment of property instead of defineProperty
  options.sham            - add a flag to not completely full polyfills
  options.enumerable      - export as enumerable property
  options.nonConfigurable - export as non-configurable property
  options.nonWritable     - export as non-writable property
  options.dontCallGetSet  - prevent calling a getter on target
  options.name            - the .name of the function if it does not match the key
  options.arity           - the .length of the function if it does not match its parameters
*/
module.exports = function (options, source) {
  var TARGET = options.target;
  var GLOBAL = options.global;
  var STATIC = options.stat;
  var FORCED, target, key, targetProperty, sourceProperty, descriptor;
  if (GLOBAL) {
    target = globalThis;
  } else if (STATIC) {
    target = globalThis[TARGET] || defineGlobalProperty(TARGET, {});
  } else {
    target = globalThis[TARGET] && globalThis[TARGET].prototype;
  }
  if (target) for (key in source) {
    sourceProperty = source[key];
    if (options.dontCallGetSet) {
      descriptor = getOwnPropertyDescriptor(target, key);
      targetProperty = descriptor && descriptor.value;
    } else targetProperty = target[key];
    FORCED = isForced(GLOBAL ? key : TARGET + (STATIC ? '.' : '#') + key, options.forced);
    // contained in target
    if (!FORCED && targetProperty !== undefined) {
      if (typeof sourceProperty == typeof targetProperty) continue;
      if (isObject(sourceProperty) && isObject(targetProperty)) copyConstructorProperties(sourceProperty, targetProperty);
    }
    // add a flag to not completely full polyfills
    if (options.sham || (targetProperty && targetProperty.sham)) {
      createNonEnumerableProperty(sourceProperty, 'sham', true);
    }
    defineBuiltIn(target, key, sourceProperty, options);
  }
};


/***/ }),
/* 3 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var check = function (it) {
  return it && it.Math === Math && it;
};

// https://github.com/zloirock/core-js/issues/86#issuecomment-115759028
module.exports =
  // eslint-disable-next-line es/no-global-this -- safe
  check(typeof globalThis == 'object' && globalThis) ||
  check(typeof window == 'object' && window) ||
  // eslint-disable-next-line no-restricted-globals -- safe
  check(typeof self == 'object' && self) ||
  check(typeof global == 'object' && global) ||
  check(typeof this == 'object' && this) ||
  // eslint-disable-next-line no-new-func -- fallback
  (function () { return this; })() || Function('return this')();


/***/ }),
/* 4 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var call = __webpack_require__(7);
var propertyIsEnumerableModule = __webpack_require__(9);
var createPropertyDescriptor = __webpack_require__(10);
var toIndexedObject = __webpack_require__(11);
var toPropertyKey = __webpack_require__(20);
var hasOwn = __webpack_require__(24);
var IE8_DOM_DEFINE = __webpack_require__(41);

// eslint-disable-next-line es/no-object-getownpropertydescriptor -- safe
var $getOwnPropertyDescriptor = Object.getOwnPropertyDescriptor;

// `Object.getOwnPropertyDescriptor` method
// https://tc39.es/ecma262/#sec-object.getownpropertydescriptor
exports.f = DESCRIPTORS ? $getOwnPropertyDescriptor : function getOwnPropertyDescriptor(O, P) {
  O = toIndexedObject(O);
  P = toPropertyKey(P);
  if (IE8_DOM_DEFINE) try {
    return $getOwnPropertyDescriptor(O, P);
  } catch (error) { /* empty */ }
  if (hasOwn(O, P)) return createPropertyDescriptor(!call(propertyIsEnumerableModule.f, O, P), O[P]);
};


/***/ }),
/* 5 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var fails = __webpack_require__(6);

// Detect IE8's incomplete defineProperty implementation
module.exports = !fails(function () {
  // eslint-disable-next-line es/no-object-defineproperty -- required for testing
  return Object.defineProperty({}, 1, { get: function () { return 7; } })[1] !== 7;
});


/***/ }),
/* 6 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

module.exports = function (exec) {
  try {
    return !!exec();
  } catch (error) {
    return true;
  }
};


/***/ }),
/* 7 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var NATIVE_BIND = __webpack_require__(8);

var call = Function.prototype.call;
// eslint-disable-next-line es/no-function-prototype-bind -- safe
module.exports = NATIVE_BIND ? call.bind(call) : function () {
  return call.apply(call, arguments);
};


/***/ }),
/* 8 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var fails = __webpack_require__(6);

module.exports = !fails(function () {
  // eslint-disable-next-line es/no-function-prototype-bind -- safe
  var test = function () { /* empty */ }.bind();
  // eslint-disable-next-line no-prototype-builtins -- safe
  return typeof test != 'function' || test.hasOwnProperty('prototype');
});


/***/ }),
/* 9 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $propertyIsEnumerable = {}.propertyIsEnumerable;
// eslint-disable-next-line es/no-object-getownpropertydescriptor -- safe
var getOwnPropertyDescriptor = Object.getOwnPropertyDescriptor;

// Nashorn ~ JDK8 bug
var NASHORN_BUG = getOwnPropertyDescriptor && !$propertyIsEnumerable.call({ 1: 2 }, 1);

// `Object.prototype.propertyIsEnumerable` method implementation
// https://tc39.es/ecma262/#sec-object.prototype.propertyisenumerable
exports.f = NASHORN_BUG ? function propertyIsEnumerable(V) {
  var descriptor = getOwnPropertyDescriptor(this, V);
  return !!descriptor && descriptor.enumerable;
} : $propertyIsEnumerable;


/***/ }),
/* 10 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

module.exports = function (bitmap, value) {
  return {
    enumerable: !(bitmap & 1),
    configurable: !(bitmap & 2),
    writable: !(bitmap & 4),
    value: value
  };
};


/***/ }),
/* 11 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var toObject = __webpack_require__(12);
var IndexedObject = __webpack_require__(17);
var requireObjectCoercible = __webpack_require__(15);

// Reuse ToObject unless string indices need the legacy fallback.
// IndexedObject itself must still accept nullish sources in Object.assign.
module.exports = IndexedObject === Object ? toObject : function (it) {
  return IndexedObject(requireObjectCoercible(it));
};


/***/ }),
/* 12 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var isObject = __webpack_require__(13);
var requireObjectCoercible = __webpack_require__(15);

var $Object = Object;

// `ToObject` abstract operation
// https://tc39.es/ecma262/#sec-toobject
module.exports = function (argument) {
  // Rhino can report `typeof this === 'object'` even when `this === undefined`.
  requireObjectCoercible(argument);
  // In Rhino < 1.9, `Object(x)` replaces a null prototype with `Object.prototype`.
  return isObject(argument) ? argument : $Object(argument);
};


/***/ }),
/* 13 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var isCallable = __webpack_require__(14);

// eslint-disable-next-line unicorn/consistent-function-style -- Babel reads the typeof directive on declarations
function isObject(it) {
  '@babel/helpers - typeof';
  return typeof it == 'object' ? it !== null : isCallable(it);
}

module.exports = isObject;


/***/ }),
/* 14 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// https://tc39.es/ecma262/#sec-IsHTMLDDA-internal-slot
var documentAll = typeof document == 'object' && document.all;

// `IsCallable` abstract operation
// https://tc39.es/ecma262/#sec-iscallable
// eslint-disable-next-line unicorn/no-typeof-undefined -- required for testing
module.exports = typeof documentAll == 'undefined' && documentAll !== undefined ? function (argument) {
  return typeof argument == 'function' || argument === documentAll;
} : function (argument) {
  return typeof argument == 'function';
};


/***/ }),
/* 15 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var isNullOrUndefined = __webpack_require__(16);

var $TypeError = TypeError;

// `RequireObjectCoercible` abstract operation
// https://tc39.es/ecma262/#sec-requireobjectcoercible
module.exports = function (it) {
  // Rhino 1.7.13 throws a Java exception when coercing an undefined receiver to a string
  if (isNullOrUndefined(it)) throw new $TypeError("Can't call method on " + (it === null ? 'null' : 'undefined'));
  return it;
};


/***/ }),
/* 16 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// we can't use just `it == null` since of `document.all` special case
// https://tc39.es/ecma262/#sec-islooselyequal
module.exports = function (it) {
  return it === null || it === undefined;
};


/***/ }),
/* 17 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var uncurryThis = __webpack_require__(18);
var fails = __webpack_require__(6);
var classof = __webpack_require__(19);

var $Object = Object;
var split = uncurryThis(''.split);

// fallback for non-array-like ES3 and non-enumerable old V8 strings
module.exports = fails(function () {
  // throws an error in rhino, see https://github.com/mozilla/rhino/issues/346
  // eslint-disable-next-line no-prototype-builtins -- safe
  return !$Object('z').propertyIsEnumerable(0);
}) ? function (it) {
  return classof(it) === 'String' ? split(it, '') : $Object(it);
} : $Object;


/***/ }),
/* 18 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var NATIVE_BIND = __webpack_require__(8);

var FunctionPrototype = Function.prototype;
var call = FunctionPrototype.call;
// eslint-disable-next-line es/no-function-prototype-bind -- safe
var uncurryThisWithBind = NATIVE_BIND && FunctionPrototype.bind.bind(call);

module.exports = NATIVE_BIND ? uncurryThisWithBind : function (fn) {
  return function () {
    return call.apply(fn, arguments);
  };
};


/***/ }),
/* 19 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var uncurryThis = __webpack_require__(18);

var toString = uncurryThis({}.toString);
var stringSlice = uncurryThis(''.slice);

module.exports = function (it) {
  return stringSlice(toString(it), 8, -1);
};


/***/ }),
/* 20 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var toPrimitive = __webpack_require__(21);
var isSymbol = __webpack_require__(22);

var $String = String;

// `ToPropertyKey` abstract operation
// https://tc39.es/ecma262/#sec-topropertykey
module.exports = function (argument) {
  var key = toPrimitive(argument, 'string');
  // Rhino 1.7.14 - 1.9.2 can treat a concatenated array index as a named property in Object.defineProperty.
  // https://github.com/mozilla/rhino/issues/2600
  return isSymbol(key) ? key : $String(key);
};


/***/ }),
/* 21 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var call = __webpack_require__(7);
var isObject = __webpack_require__(13);
var isSymbol = __webpack_require__(22);
var getMethod = __webpack_require__(34);
var ordinaryToPrimitive = __webpack_require__(37);
var wellKnownSymbol = __webpack_require__(38);

var $TypeError = TypeError;
var TO_PRIMITIVE = wellKnownSymbol('toPrimitive');

// `ToPrimitive` abstract operation
// https://tc39.es/ecma262/#sec-toprimitive
module.exports = function (input, pref) {
  if (!isObject(input) || isSymbol(input)) return input;
  var exoticToPrim = getMethod(input, TO_PRIMITIVE);
  var result;
  if (exoticToPrim !== undefined) {
    if (pref === undefined) pref = 'default';
    result = call(exoticToPrim, input, pref);
    if (!isObject(result) || isSymbol(result)) return result;
    throw new $TypeError("Can't convert object to primitive value");
  }
  if (pref === undefined) pref = 'number';
  return ordinaryToPrimitive(input, pref);
};


/***/ }),
/* 22 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var getBuiltIn = __webpack_require__(23);
var hasOwn = __webpack_require__(24);
var isObject = __webpack_require__(13);
var isPrototypeOf = __webpack_require__(25);
var shared = __webpack_require__(26);
var NATIVE_SYMBOL = __webpack_require__(29);
var USE_SYMBOL_AS_UID = __webpack_require__(33);

// eslint-disable-next-line unicorn/consistent-function-style -- Babel reads the typeof directive on declarations
function isNativeSymbol(it) {
  '@babel/helpers - typeof';
  return typeof it == 'symbol';
}

module.exports = USE_SYMBOL_AS_UID ? isNativeSymbol : function (it) {
  // Standalone well-known symbol entries can expose their string keys before Symbol is installed.
  if (typeof it === 'string') {
    var wks = shared.wks;
    for (var name in wks) {
      if (hasOwn(wks, name) && wks[name] === it) return true;
    }
    return false;
  }
  if (!isObject(it)) return false;
  if (shared.symbols) {
    // Requiring internal-state here would introduce a cycle through to-property-key.
    var state = shared.state && shared.state.get(it);
    var key = shared.keys && shared.keys.state;
    if (!state && key && hasOwn(it, key)) state = it[key];
    return !!state && state.type === 'Symbol' && state.facade === it;
  }
  // An external Symbol shim can have its own objects and no core-js registry.
  var $Symbol = NATIVE_SYMBOL && getBuiltIn('Symbol');
  return !!$Symbol && isPrototypeOf($Symbol.prototype, it);
};


/***/ }),
/* 23 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var globalThis = __webpack_require__(3);
var isCallable = __webpack_require__(14);

var aFunction = function (argument) {
  return isCallable(argument) ? argument : undefined;
};

module.exports = function (namespace, method) {
  return arguments.length < 2 ? aFunction(globalThis[namespace]) : globalThis[namespace] && globalThis[namespace][method];
};


/***/ }),
/* 24 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var uncurryThis = __webpack_require__(18);
var requireObjectCoercible = __webpack_require__(15);

// Rhino 1.7.15-1.9.3 `Object.hasOwn` rejects primitives.
// Use `hasOwnProperty` to avoid feature detection in this widely used helper.
var hasOwnProperty = uncurryThis({}.hasOwnProperty);

// `HasOwnProperty` abstract operation
// https://tc39.es/ecma262/#sec-hasownproperty
module.exports = function hasOwn(it, key) {
  // `hasOwnProperty` boxes primitives but can convert the key before checking `this`.
  return hasOwnProperty(requireObjectCoercible(it), key);
};


/***/ }),
/* 25 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var uncurryThis = __webpack_require__(18);

module.exports = uncurryThis({}.isPrototypeOf);


/***/ }),
/* 26 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var IS_PURE = __webpack_require__(27);
var globalThis = __webpack_require__(3);
var defineGlobalProperty = __webpack_require__(28);

var SHARED = '__core-js_shared__';
var store = module.exports = globalThis[SHARED] || defineGlobalProperty(SHARED, {});

(store.versions || (store.versions = [])).push({
  version: '3.52.0',
  mode: IS_PURE ? 'pure' : 'global',
  // eslint-disable-next-line no-restricted-syntax -- the copyright stays readable in the sources
  copyright: '© 2013–2025 Denis Pushkarev (zloirock.ru), 2025–2026 CoreJS Company (core-js.io). All rights reserved.',
  license: 'https://github.com/zloirock/core-js/blob/v3.52.0/LICENSE',
  source: 'https://github.com/zloirock/core-js'
});


/***/ }),
/* 27 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

module.exports = false;


/***/ }),
/* 28 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var globalThis = __webpack_require__(3);

// eslint-disable-next-line es/no-object-defineproperty -- safe
var defineProperty = Object.defineProperty;

module.exports = function (key, value) {
  try {
    defineProperty(globalThis, key, { value: value, configurable: true, writable: true });
  } catch (error) {
    globalThis[key] = value;
  } return value;
};


/***/ }),
/* 29 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

/* eslint-disable es/no-symbol -- required for testing */
var V8_VERSION = __webpack_require__(30);
var fails = __webpack_require__(6);
var globalThis = __webpack_require__(3);

var $String = globalThis.String;

// eslint-disable-next-line es/no-object-getownpropertysymbols -- required for testing
module.exports = !!Object.getOwnPropertySymbols && !fails(function () {
  var symbol = Symbol('symbol detection');
  // Chrome 38 Symbol has incorrect toString conversion
  // `get-own-property-symbols` polyfill symbols converted to object are not Symbol instances
  // nb: Do not call `String` directly to avoid this being optimized out to `symbol+''` which will,
  // of course, fail.
  return !$String(symbol) || !(Object(symbol) instanceof Symbol) ||
    // Chrome 38-40 symbols are not inherited from DOM collections prototypes to instances
    !Symbol.sham && V8_VERSION && V8_VERSION < 41;
});


/***/ }),
/* 30 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var globalThis = __webpack_require__(3);
var userAgent = __webpack_require__(31);
var ENVIRONMENT = __webpack_require__(32);

var process = globalThis.process;
var Deno = globalThis.Deno;
var versions = process && process.versions || Deno && Deno.version;
// Bun is based on JavaScriptCore, but reports a V8 version for compatibility with NodeJS
var v8 = versions && ENVIRONMENT !== 'BUN' && versions.v8;
var match, version;

if (v8) {
  match = v8.split('.');
  // in old Chrome, versions of V8 isn't V8 = Chrome / 10
  // but their correct versions are not interesting for us
  version = match[0] > 0 && match[0] < 4 ? 1 : +(match[0] + match[1]);
}

// BrowserFS NodeJS `process` polyfill incorrectly set `.v8` to `0.0`
// so check `userAgent` even if `.v8` exists, but 0
if (!version && userAgent && !/Ladybird\//.test(userAgent)) {
  match = userAgent.match(/Edge\/(\d+)/);
  if (!match || match[1] >= 74) {
    match = userAgent.match(/Chrome\/(\d+)/);
    if (match) version = +match[1];
  }
}

module.exports = version;


/***/ }),
/* 31 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var globalThis = __webpack_require__(3);

var navigator = globalThis.navigator;
var userAgent = navigator && navigator.userAgent;

module.exports = userAgent ? String(userAgent) : '';


/***/ }),
/* 32 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

/* global Bun, Deno -- detection */
var globalThis = __webpack_require__(3);
var userAgent = __webpack_require__(31);
var classof = __webpack_require__(19);

var userAgentStartsWith = function (string) {
  return userAgent.slice(0, string.length) === string;
};

module.exports = (function () {
  if (userAgentStartsWith('Bun/')) return 'BUN';
  if (userAgentStartsWith('Cloudflare-Workers')) return 'CLOUDFLARE';
  if (userAgentStartsWith('Deno/')) return 'DENO';
  if (userAgentStartsWith('Node.js/')) return 'NODE';
  if (globalThis.Bun && typeof Bun.version == 'string') return 'BUN';
  if (globalThis.Deno && typeof Deno.version == 'object') return 'DENO';
  if (classof(globalThis.process) === 'process') return 'NODE';
  if (globalThis.window && globalThis.document) return 'BROWSER';
  if ('ScriptApp' in globalThis && 'Utilities' in globalThis) return 'GAS';
  return 'REST';
})();


/***/ }),
/* 33 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

/* eslint-disable es/no-symbol -- required for testing */
var NATIVE_SYMBOL = __webpack_require__(29);

// eslint-disable-next-line unicorn/consistent-function-style -- Babel reads the typeof directive on declarations
function canUseSymbol() {
  '@babel/helpers - typeof';
  return !Symbol.sham && typeof Symbol.iterator == 'symbol';
}

module.exports = NATIVE_SYMBOL && canUseSymbol();


/***/ }),
/* 34 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var aCallable = __webpack_require__(35);
var isNullOrUndefined = __webpack_require__(16);

// `GetMethod` abstract operation
// https://tc39.es/ecma262/#sec-getmethod
module.exports = function (V, P) {
  var func = V[P];
  return isNullOrUndefined(func) ? undefined : aCallable(func);
};


/***/ }),
/* 35 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var isCallable = __webpack_require__(14);
var tryToString = __webpack_require__(36);

var $TypeError = TypeError;

// `Assert: IsCallable(argument) is true`
module.exports = function (argument) {
  if (isCallable(argument)) return argument;
  throw new $TypeError(tryToString(argument) + ' is not a function');
};


/***/ }),
/* 36 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $String = String;

module.exports = function (argument) {
  try {
    return $String(argument);
  } catch (error) {
    return 'Object';
  }
};


/***/ }),
/* 37 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var call = __webpack_require__(7);
var isCallable = __webpack_require__(14);
var isObject = __webpack_require__(13);

var $TypeError = TypeError;

// `OrdinaryToPrimitive` abstract operation
// https://tc39.es/ecma262/#sec-ordinarytoprimitive
module.exports = function (input, pref) {
  var fn, val;
  if (pref === 'string' && isCallable(fn = input.toString) && !isObject(val = call(fn, input))) return val;
  if (isCallable(fn = input.valueOf) && !isObject(val = call(fn, input))) return val;
  if (pref !== 'string' && isCallable(fn = input.toString) && !isObject(val = call(fn, input))) return val;
  throw new $TypeError("Can't convert object to primitive value");
};


/***/ }),
/* 38 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var globalThis = __webpack_require__(3);
var shared = __webpack_require__(39);
var hasOwn = __webpack_require__(24);
var uid = __webpack_require__(40);
var NATIVE_SYMBOL = __webpack_require__(29);
var USE_SYMBOL_AS_UID = __webpack_require__(33);

var Symbol = globalThis.Symbol;
var WellKnownSymbolsStore = shared('wks');
var createWellKnownSymbol = USE_SYMBOL_AS_UID ? Symbol['for'] || Symbol : Symbol && Symbol.withoutSetter || uid;

module.exports = function (name) {
  if (!hasOwn(WellKnownSymbolsStore, name)) {
    WellKnownSymbolsStore[name] = NATIVE_SYMBOL && hasOwn(Symbol, name)
      ? Symbol[name]
      : createWellKnownSymbol('Symbol.' + name);
  } return WellKnownSymbolsStore[name];
};


/***/ }),
/* 39 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var store = __webpack_require__(26);
// eslint-disable-next-line es/no-object-create -- safe
var create = Object.create || Object;

module.exports = function (key, value) {
  return store[key] || (store[key] = value || create(null));
};


/***/ }),
/* 40 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var uncurryThis = __webpack_require__(18);

var id = 0;
var postfix = Math.random();
var toString = uncurryThis(1.1.toString);

module.exports = function (key) {
  return 'Symbol(' + (key === undefined ? '' : key) + ')_' + toString(++id + postfix, 36);
};


/***/ }),
/* 41 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var fails = __webpack_require__(6);
var createElement = __webpack_require__(42);

// Thanks to IE8 for its funny defineProperty
module.exports = !DESCRIPTORS && !fails(function () {
  // eslint-disable-next-line es/no-object-defineproperty -- required for testing
  return Object.defineProperty(createElement('div'), 'a', {
    get: function () { return 7; }
  }).a !== 7;
});


/***/ }),
/* 42 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var globalThis = __webpack_require__(3);
var isObject = __webpack_require__(13);

var document = globalThis.document;
// typeof document.createElement is 'object' in old IE
var EXISTS = isObject(document) && isObject(document.createElement);

module.exports = function (it) {
  return EXISTS ? document.createElement(it) : {};
};


/***/ }),
/* 43 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var definePropertyModule = __webpack_require__(44);
var createPropertyDescriptor = __webpack_require__(10);

module.exports = DESCRIPTORS ? function (object, key, value) {
  return definePropertyModule.f(object, key, createPropertyDescriptor(1, value));
} : function (object, key, value) {
  object[key] = value;
  return object;
};


/***/ }),
/* 44 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var IE8_DOM_DEFINE = __webpack_require__(41);
var V8_PROTOTYPE_DEFINE_BUG = __webpack_require__(45);
var anObject = __webpack_require__(46);
var toPropertyKey = __webpack_require__(20);

var $TypeError = TypeError;
// eslint-disable-next-line es/no-object-defineproperty -- safe
var $defineProperty = Object.defineProperty;
// eslint-disable-next-line es/no-object-getownpropertydescriptor -- safe
var $getOwnPropertyDescriptor = Object.getOwnPropertyDescriptor;
var ENUMERABLE = 'enumerable';
var CONFIGURABLE = 'configurable';
var WRITABLE = 'writable';

// `Object.defineProperty` method
// https://tc39.es/ecma262/#sec-object.defineproperty
exports.f = DESCRIPTORS ? V8_PROTOTYPE_DEFINE_BUG ? function defineProperty(O, P, Attributes) {
  anObject(O);
  P = toPropertyKey(P);
  anObject(Attributes);
  if (typeof O === 'function' && P === 'prototype' && 'value' in Attributes && WRITABLE in Attributes && !Attributes[WRITABLE]) {
    var current = $getOwnPropertyDescriptor(O, P);
    if (current && current[WRITABLE]) {
      O[P] = Attributes.value;
      Attributes = {
        configurable: CONFIGURABLE in Attributes ? Attributes[CONFIGURABLE] : current[CONFIGURABLE],
        enumerable: ENUMERABLE in Attributes ? Attributes[ENUMERABLE] : current[ENUMERABLE],
        writable: false
      };
    }
  } return $defineProperty(O, P, Attributes);
} : $defineProperty : function defineProperty(O, P, Attributes) {
  anObject(O);
  P = toPropertyKey(P);
  anObject(Attributes);
  if (IE8_DOM_DEFINE) try {
    return $defineProperty(O, P, Attributes);
  } catch (error) { /* empty */ }
  if ('get' in Attributes || 'set' in Attributes) throw new $TypeError('Accessors not supported');
  if ('value' in Attributes) O[P] = Attributes.value;
  return O;
};


/***/ }),
/* 45 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var fails = __webpack_require__(6);

// V8 ~ Chrome 36-
// https://issues.chromium.org/issues/41480541
module.exports = DESCRIPTORS && fails(function () {
  // eslint-disable-next-line es/no-object-defineproperty -- required for testing
  return Object.defineProperty(function () { /* empty */ }, 'prototype', {
    value: 42,
    writable: false
  }).prototype !== 42;
});


/***/ }),
/* 46 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var isObject = __webpack_require__(13);

var $String = String;
var $TypeError = TypeError;

// `Assert: Type(argument) is Object`
module.exports = function (argument) {
  if (isObject(argument)) return argument;
  throw new $TypeError($String(argument) + ' is not an object');
};


/***/ }),
/* 47 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var isCallable = __webpack_require__(14);
var definePropertyModule = __webpack_require__(44);
var makeBuiltIn = __webpack_require__(48);
var defineGlobalProperty = __webpack_require__(28);

module.exports = function (O, key, value, options) {
  if (!options) options = {};
  var simple = options.enumerable;
  var name = options.name !== undefined ? options.name : key;
  if (isCallable(value)) makeBuiltIn(value, name, options);
  if (options.global) {
    if (simple) O[key] = value;
    else defineGlobalProperty(key, value);
  } else {
    try {
      if (options.unsafe) {
        if (O[key]) simple = true;
      // In IE8- assigning to an existing built-in preserves its non-enumerability.
      // In V8 `delete` switches built-ins to the slow dictionary mode.
      } else if (simple) delete O[key];
    } catch (error) { /* empty */ }
    if (simple) O[key] = value;
    else definePropertyModule.f(O, key, {
      value: value,
      enumerable: false,
      configurable: !options.nonConfigurable,
      writable: !options.nonWritable
    });
  } return O;
};


/***/ }),
/* 48 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var uncurryThis = __webpack_require__(18);
var fails = __webpack_require__(6);
var isCallable = __webpack_require__(14);
var hasOwn = __webpack_require__(24);
var DESCRIPTORS = __webpack_require__(5);
var CONFIGURABLE_FUNCTION_NAME = __webpack_require__(49).CONFIGURABLE;
var inspectSource = __webpack_require__(50);
var InternalStateModule = __webpack_require__(51);

var enforceInternalState = InternalStateModule.enforce;
var getInternalState = InternalStateModule.get;
var $String = String;
// eslint-disable-next-line es/no-object-defineproperty -- safe
var defineProperty = Object.defineProperty;
var stringSlice = uncurryThis(''.slice);
var replace = uncurryThis(''.replace);
var join = uncurryThis([].join);

var CONFIGURABLE_LENGTH = DESCRIPTORS && !fails(function () {
  return defineProperty(function () { /* empty */ }, 'length', { value: 8 }).length !== 8;
});

var TEMPLATE = String(String).split('String');

var makeBuiltIn = module.exports = function (value, name, options) {
  if (stringSlice($String(name), 0, 7) === 'Symbol(') {
    name = '[' + replace($String(name), /^Symbol\(([^)]*)\).*$/, '$1') + ']';
  }
  if (options && options.getter) name = 'get ' + name;
  if (options && options.setter) name = 'set ' + name;
  if (!hasOwn(value, 'name') || (CONFIGURABLE_FUNCTION_NAME && value.name !== name)) {
    if (DESCRIPTORS) defineProperty(value, 'name', { value: name, configurable: true });
    else value.name = name;
  }
  if (CONFIGURABLE_LENGTH && options && hasOwn(options, 'arity') && value.length !== options.arity) {
    defineProperty(value, 'length', { value: options.arity });
  }
  try {
    if (options && hasOwn(options, 'constructor') && options.constructor) {
      if (DESCRIPTORS) defineProperty(value, 'prototype', { writable: false });
    // in V8 ~ Chrome 53, prototypes of some methods, like `Array.prototype.values`, are non-writable
    } else if (value.prototype) value.prototype = undefined;
  } catch (error) { /* empty */ }
  var state = enforceInternalState(value);
  if (!hasOwn(state, 'source')) {
    state.source = join(TEMPLATE, typeof name == 'string' ? name : '');
  } return value;
};

// add fake Function#toString for correct work wrapped methods / constructors with methods like LoDash isNative
// eslint-disable-next-line no-extend-native -- required
Function.prototype.toString = makeBuiltIn(function toString() {
  return isCallable(this) && getInternalState(this).source || inspectSource(this);
}, 'toString');


/***/ }),
/* 49 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var hasOwn = __webpack_require__(24);

var FunctionPrototype = Function.prototype;
// eslint-disable-next-line es/no-object-getownpropertydescriptor -- safe
var getDescriptor = DESCRIPTORS && Object.getOwnPropertyDescriptor;

var EXISTS = hasOwn(FunctionPrototype, 'name');
// additional protection from minified / mangled / dropped function names
var PROPER = EXISTS && function something() { /* empty */ }.name === 'something';
var CONFIGURABLE = EXISTS && (!DESCRIPTORS || (DESCRIPTORS && getDescriptor(FunctionPrototype, 'name').configurable));

module.exports = {
  EXISTS: EXISTS,
  PROPER: PROPER,
  CONFIGURABLE: CONFIGURABLE
};


/***/ }),
/* 50 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var uncurryThis = __webpack_require__(18);
var isCallable = __webpack_require__(14);
var store = __webpack_require__(26);

var functionToString = uncurryThis(Function.toString);

// this helper broken in `core-js@3.4.1-3.4.4`, so we can't use `shared` helper
if (!isCallable(store.inspectSource)) {
  store.inspectSource = function (it) {
    return functionToString(it);
  };
}

module.exports = store.inspectSource;


/***/ }),
/* 51 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var NATIVE_WEAK_MAP = __webpack_require__(52);
var globalThis = __webpack_require__(3);
var isObject = __webpack_require__(13);
var createNonEnumerableProperty = __webpack_require__(43);
var hasOwn = __webpack_require__(24);
var shared = __webpack_require__(26);
var sharedKey = __webpack_require__(53);
var hiddenKeys = __webpack_require__(54);

var OBJECT_ALREADY_INITIALIZED = 'Object already initialized';
var TypeError = globalThis.TypeError;
var WeakMap = globalThis.WeakMap;
var set, get, has;

var enforce = function (it) {
  return has(it) ? get(it) : set(it, {});
};

var getterFor = function (TYPE) {
  return function (it) {
    var state;
    if (!isObject(it) || (state = get(it)).type !== TYPE) {
      throw new TypeError('Incompatible receiver, ' + TYPE + ' required');
    } return state;
  };
};

if (NATIVE_WEAK_MAP || shared.state) {
  var store = shared.state || (shared.state = new WeakMap());
  /* eslint-disable no-self-assign -- prototype methods protection */
  store.get = store.get;
  store.has = store.has;
  store.set = store.set;
  /* eslint-enable no-self-assign -- prototype methods protection */
  set = function (it, metadata) {
    if (store.has(it)) throw new TypeError(OBJECT_ALREADY_INITIALIZED);
    metadata.facade = it;
    store.set(it, metadata);
    return metadata;
  };
  get = function (it) {
    return store.get(it) || {};
  };
  has = function (it) {
    return store.has(it);
  };
} else {
  var STATE = sharedKey('state');
  hiddenKeys[STATE] = true;
  set = function (it, metadata) {
    if (hasOwn(it, STATE)) throw new TypeError(OBJECT_ALREADY_INITIALIZED);
    metadata.facade = it;
    createNonEnumerableProperty(it, STATE, metadata);
    return metadata;
  };
  get = function (it) {
    return hasOwn(it, STATE) ? it[STATE] : {};
  };
  has = function (it) {
    return hasOwn(it, STATE);
  };
}

module.exports = {
  set: set,
  get: get,
  has: has,
  enforce: enforce,
  getterFor: getterFor
};


/***/ }),
/* 52 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var globalThis = __webpack_require__(3);
var isCallable = __webpack_require__(14);

var WeakMap = globalThis.WeakMap;

module.exports = isCallable(WeakMap) && /native code/.test(String(WeakMap));


/***/ }),
/* 53 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var shared = __webpack_require__(39);
var uid = __webpack_require__(40);

var keys = shared('keys');

module.exports = function (key) {
  return keys[key] || (keys[key] = uid(key));
};


/***/ }),
/* 54 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// TODO: Remove the fallback in `core-js@4`
module.exports = Object.create ? Object.create(null) : {};


/***/ }),
/* 55 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var hasOwn = __webpack_require__(24);
var ownKeys = __webpack_require__(56);
var getOwnPropertyDescriptorModule = __webpack_require__(4);
var definePropertyModule = __webpack_require__(44);

module.exports = function (target, source, exceptions) {
  var keys = ownKeys(source);
  var defineProperty = definePropertyModule.f;
  var getOwnPropertyDescriptor = getOwnPropertyDescriptorModule.f;
  for (var i = 0; i < keys.length; i++) {
    var key = keys[i];
    if (!hasOwn(target, key) && !(exceptions && hasOwn(exceptions, key))) {
      defineProperty(target, key, getOwnPropertyDescriptor(source, key));
    }
  }
};


/***/ }),
/* 56 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var globalThis = __webpack_require__(3);
var uncurryThis = __webpack_require__(18);
var V8_NAMES_ORDER_BUG = __webpack_require__(57);
var getOwnPropertyNamesModule = __webpack_require__(58);
var getOwnPropertySymbolsModule = __webpack_require__(68);
var anObject = __webpack_require__(46);

var result = globalThis.Reflect && globalThis.Reflect.ownKeys;

if (!result) {
  var $String = String;
  var concat = uncurryThis([].concat);
  // eslint-disable-next-line es/no-object-keys -- safe
  var nativeObjectKeys = Object.keys;
  // eslint-disable-next-line es/no-object-create -- safe
  var nativeObjectCreate = Object.create;

  // True when `names` already matches `Object.keys` order (or has <= 1 non-index key) without migrating `it`.
  var hasOrderedNames = function (it, names) {
    var length = names.length;
    if (length < 2) return true;
    var key = names[length - 2];
    var number = key >>> 0;
    if ($String(number) === key && number !== 0xFFFFFFFF) return true;
    var keys = nativeObjectKeys(it);
    if (keys.length !== length) return false;
    for (var index = 0; index < length; index++) {
      if (names[index] !== keys[index]) return false;
    }
    return true;
  };

  // all object keys, includes non-enumerable and symbols
  result = function ownKeys(it) {
    anObject(it);
    var names = getOwnPropertyNamesModule.f(it);
    var getOwnPropertySymbols = getOwnPropertySymbolsModule.f;
    var symbols = getOwnPropertySymbols ? getOwnPropertySymbols(it) : null;
    if (V8_NAMES_ORDER_BUG && it !== globalThis) {
      var namesOrdered = hasOrderedNames(it, names);
      var symbolsUnordered = symbols && symbols.length > 1;
      if (!namesOrdered || symbolsUnordered) {
        // Using `it` as a prototype triggers V8 `MigrateSlowToFast`, restoring exact creation order
        // for strings, non-enumerables, and symbols up to V8's fast-property limit (~1022 properties).
        nativeObjectCreate(it);
        if (!namesOrdered) names = getOwnPropertyNamesModule.f(it);
        if (symbolsUnordered) symbols = getOwnPropertySymbols(it);
      }
    }
    return symbols && symbols.length ? concat(names, symbols) : names;
  };
}

module.exports = result;


/***/ }),
/* 57 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var fails = __webpack_require__(6);

// `Object.getOwnPropertyNames` in V8 < 4.9 (Chrome < 49, Node < 6) returns dictionary keys in hash table order.
module.exports = DESCRIPTORS && fails(function () {
  var object = { _: 0 };
  var keys = 'qwertyuiopasdfghjklz';
  var index = 0;
  while (index < keys.length) object[keys.charAt(index)] = index++;
  delete object._;
  // eslint-disable-next-line es/no-object-getownpropertynames -- required for testing
  return Object.getOwnPropertyNames(object).join('') !== keys;
});


/***/ }),
/* 58 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var fails = __webpack_require__(6);
var getBuiltIn = __webpack_require__(23);
var toIndexedObject = __webpack_require__(11);
var internalObjectKeys = __webpack_require__(59);
var enumBugKeys = __webpack_require__(67);

// eslint-disable-next-line es/no-object-getownpropertynames -- safe
var nativeGetOwnPropertyNames = Object.getOwnPropertyNames;
var ownKeys = getBuiltIn('Reflect', 'ownKeys');
var Proxy = getBuiltIn('Proxy');
var iterator = Proxy && getBuiltIn('Symbol', 'iterator');
var hiddenKeys = enumBugKeys.concat('length', 'prototype');

// Rhino throws if a proxy's ownKeys trap reports a symbol.
var PROXY_SYMBOL_BUG = ownKeys && typeof iterator == 'symbol' && !fails(function () {
  var proxy = new Proxy({}, { ownKeys: function () { return [iterator]; } });
  return !fails(function () { return nativeGetOwnPropertyNames(proxy).length; }) || ownKeys(proxy)[0] !== iterator;
});

// `Object.getOwnPropertyNames` method
// https://tc39.es/ecma262/#sec-object.getownpropertynames
exports.f = PROXY_SYMBOL_BUG ? function getOwnPropertyNames(O) {
  var keys = ownKeys(toIndexedObject(O));
  var length = 0;
  for (var i = 0; i < keys.length; i++) {
    if (typeof keys[i] == 'string') keys[length++] = keys[i];
  }
  keys.length = length;
  return keys;
} : nativeGetOwnPropertyNames || function getOwnPropertyNames(O) {
  return internalObjectKeys(O, hiddenKeys);
};


/***/ }),
/* 59 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var uncurryThis = __webpack_require__(18);
var hasOwn = __webpack_require__(24);
var toIndexedObject = __webpack_require__(11);
var indexOf = __webpack_require__(60).indexOf;
var hiddenKeys = __webpack_require__(54);

var push = uncurryThis([].push);

module.exports = function (object, names) {
  var O = toIndexedObject(object);
  var i = 0;
  var result = [];
  var key;
  for (key in O) !hasOwn(hiddenKeys, key) && hasOwn(O, key) && push(result, key);
  // Don't enum bug & hidden keys
  while (names.length > i) if (hasOwn(O, key = names[i++])) {
    ~indexOf(result, key) || push(result, key);
  }
  return result;
};


/***/ }),
/* 60 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var hasIndex = __webpack_require__(61);
var toIndexedObject = __webpack_require__(11);
var toAbsoluteIndex = __webpack_require__(62);
var lengthOfArrayLike = __webpack_require__(65);

// `Array.prototype.{ indexOf, includes }` methods implementation
var createMethod = function (IS_INCLUDES) {
  return function ($this, el, fromIndex) {
    var O = toIndexedObject($this);
    var length = lengthOfArrayLike(O);
    if (length === 0) return !IS_INCLUDES && -1;
    var index = toAbsoluteIndex(fromIndex, length);
    var value;
    // Array#includes uses SameValueZero equality algorithm
    // eslint-disable-next-line no-self-compare -- NaN check
    if (IS_INCLUDES && el !== el) while (length > index) {
      value = O[index++];
      // eslint-disable-next-line no-self-compare -- NaN check
      if (value !== value) return true;
    // Array#indexOf ignores holes, Array#includes - not
    } else for (;length > index; index++) {
      if ((IS_INCLUDES || hasIndex(O, index)) && O[index] === el) return IS_INCLUDES || index || 0;
    } return !IS_INCLUDES && -1;
  };
};

module.exports = {
  // `Array.prototype.includes` method
  // https://tc39.es/ecma262/#sec-array.prototype.includes
  includes: createMethod(true),
  // `Array.prototype.indexOf` method
  // https://tc39.es/ecma262/#sec-array.prototype.indexof
  indexOf: createMethod(false)
};


/***/ }),
/* 61 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $String = String;

// V8 3.31 - 4.6 (Chrome 41-46, io.js 1-3, Node 4-5) skips inherited indices
// beyond the length of a packed array when the key is a number.
// Introduced by the splice optimization in https://issues.chromium.org/42207024#comment5
// Removed from `in` in V8 4.7 by https://github.com/v8/v8/commit/3dc9b122fa9f7d551e05f5b9d7415bcfdcac92db
// V8 fixed the same check in its array methods separately in https://github.com/v8/v8/commit/01d228f3cd0125250bb94f1330f9c697568a4768
var NEEDS_STRING = true;
try {
  var array = [];
  var prototype = { 0: 1 };
  // eslint-disable-next-line es/no-object-setprototypeof -- detection
  var setPrototypeOf = Object.setPrototypeOf;
  if (setPrototypeOf) setPrototypeOf(array, prototype);
  // eslint-disable-next-line no-proto -- fallback for engines without Object.setPrototypeOf
  else array.__proto__ = prototype;
  // With both setters missing, the literal still inherits in V8. IE <= 10 treats __proto__ as an own key.
  NEEDS_STRING = '0' in array ? !(0 in array) : '0' in { __proto__: prototype };
} catch (error) { /* empty */ }

module.exports = function (object, index) {
  return (NEEDS_STRING ? $String(index) : index) in object;
};


/***/ }),
/* 62 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var toIntegerOrInfinity = __webpack_require__(63);

var max = Math.max;
var min = Math.min;

// Helper for a popular repeating case of the spec:
// Let integer be ? ToInteger(index).
// If integer < 0, let result be max((length + integer), 0); else let result be min(integer, length).
module.exports = function (index, length) {
  var integer = toIntegerOrInfinity(index);
  return integer < 0 ? max(integer + length, 0) : min(integer, length);
};


/***/ }),
/* 63 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var trunc = __webpack_require__(64);

// `ToIntegerOrInfinity` abstract operation
// https://tc39.es/ecma262/#sec-tointegerorinfinity
module.exports = function (argument) {
  var number = +argument;
  // eslint-disable-next-line no-self-compare -- NaN check
  return number !== number || number === 0 ? 0 : trunc(number);
};


/***/ }),
/* 64 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var ceil = Math.ceil;
var floor = Math.floor;

// `Math.trunc` method
// https://tc39.es/ecma262/#sec-math.trunc
// eslint-disable-next-line es/no-math-trunc -- safe
module.exports = Math.trunc || function trunc(x) {
  var n = +x;
  return (n > 0 ? floor : ceil)(n);
};


/***/ }),
/* 65 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var toLength = __webpack_require__(66);

// `LengthOfArrayLike` abstract operation
// https://tc39.es/ecma262/#sec-lengthofarraylike
module.exports = function (obj) {
  return toLength(obj.length);
};


/***/ }),
/* 66 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var toIntegerOrInfinity = __webpack_require__(63);

var min = Math.min;

// `ToLength` abstract operation
// https://tc39.es/ecma262/#sec-tolength
module.exports = function (argument) {
  var len = toIntegerOrInfinity(argument);
  return len > 0 ? min(len, 0x1FFFFFFFFFFFFF) : 0; // 2 ** 53 - 1 == 9007199254740991
};


/***/ }),
/* 67 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// IE8- don't enum bug keys
module.exports = [
  'constructor',
  'hasOwnProperty',
  'isPrototypeOf',
  'propertyIsEnumerable',
  'toLocaleString',
  'toString',
  'valueOf'
];


/***/ }),
/* 68 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// eslint-disable-next-line es/no-object-getownpropertysymbols -- safe
exports.f = Object.getOwnPropertySymbols;


/***/ }),
/* 69 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var fails = __webpack_require__(6);
var isCallable = __webpack_require__(14);

var replacement = /#|\.prototype\./;

var isForced = function (feature, detection) {
  var value = data[normalize(feature)];
  return value === POLYFILL ? true
    : value === NATIVE ? false
    : isCallable(detection) ? fails(detection)
    : !!detection;
};

var normalize = isForced.normalize = function (string) {
  return String(string).replace(replacement, '.').toLowerCase();
};

var data = isForced.data = {};
var NATIVE = isForced.NATIVE = 'N';
var POLYFILL = isForced.POLYFILL = 'P';

module.exports = isForced;


/***/ }),
/* 70 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var fails = __webpack_require__(6);
var isObject = __webpack_require__(13);
var isSymbol = __webpack_require__(22);
var toPrimitive = __webpack_require__(21);
var USE_SYMBOL_AS_UID = __webpack_require__(33);

var $Object = Object;
var $String = String;
var $TypeError = TypeError;

// ChakraCore converts `Object(Symbol())` via `String()` without calling `ToPrimitive`
var BROKEN_BOXED_SYMBOL = USE_SYMBOL_AS_UID && !fails(function () {
  // eslint-disable-next-line es/no-symbol -- guarded by USE_SYMBOL_AS_UID
  $String($Object(Symbol('toString detection')));
});

module.exports = function (argument) {
  if (typeof argument == 'string') return argument;
  if (BROKEN_BOXED_SYMBOL && isObject(argument)) argument = toPrimitive(argument, 'string');
  if (isSymbol(argument)) throw new $TypeError('Cannot convert a Symbol value to a string');
  return $String(argument);
};


/***/ }),
/* 71 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $TypeError = TypeError;

module.exports = function (passed, required) {
  if (passed < required) throw new $TypeError('Not enough arguments');
  return passed;
};


/***/ }),
/* 72 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var commonAlphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
var base64Alphabet = commonAlphabet + '+/';
var base64UrlAlphabet = commonAlphabet + '-_';

var inverse = function (characters) {
  // TODO: use `Object.create(null)` in `core-js@4`
  var result = {};
  var index = 0;
  for (; index < 64; index++) result[characters.charAt(index)] = index;
  return result;
};

module.exports = {
  i2c: base64Alphabet,
  c2i: inverse(base64Alphabet),
  i2cUrl: base64UrlAlphabet,
  c2iUrl: inverse(base64UrlAlphabet)
};


/***/ }),
/* 73 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $ = __webpack_require__(2);
var globalThis = __webpack_require__(3);
var getBuiltIn = __webpack_require__(23);
var uncurryThis = __webpack_require__(18);
var call = __webpack_require__(7);
var fails = __webpack_require__(6);
var toString = __webpack_require__(70);
var validateArgumentsLength = __webpack_require__(71);
var i2c = __webpack_require__(72).i2c;

var $btoa = getBuiltIn('btoa');
var $Array = Array;
var join = uncurryThis([].join);
var charAt = uncurryThis(''.charAt);
var charCodeAt = uncurryThis(''.charCodeAt);

var BASIC = !!$btoa && !fails(function () {
  return $btoa('hi') !== 'aGk=';
});

// Deno < 1.7.5 and Bun < 0.5.9 throw an incorrect error
var INCORRECT_ENCODING = BASIC && fails(function () {
  try {
    $btoa('\u0100');
  } catch (error) {
    return error.name !== 'InvalidCharacterError';
  }
  return true;
});

var NO_ARG_RECEIVING_CHECK = BASIC && !fails(function () {
  $btoa();
});

var WRONG_ARG_CONVERSION = BASIC && fails(function () {
  return $btoa(null) !== 'bnVsbA==';
});

var WRONG_ARITY = BASIC && $btoa.length !== 1;

var FORCED = !BASIC || INCORRECT_ENCODING || NO_ARG_RECEIVING_CHECK || WRONG_ARG_CONVERSION || WRONG_ARITY;

// `btoa` method
// https://html.spec.whatwg.org/multipage/webappapis.html#dom-btoa
$({ global: true, bind: true, enumerable: true, forced: FORCED }, {
  btoa: function btoa(data) {
    validateArgumentsLength(arguments.length, 1);
    // `webpack` dev server bug on IE global methods - use call(fn, global, ...)
    if (BASIC && !INCORRECT_ENCODING) return call($btoa, globalThis, toString(data));
    var string = toString(data);
    // (string.length + 2) / 3) and then truncating to integer
    // does the ceil automatically.  << 2 will truncate the integer
    // while also doing *4.  ceil(length / 3) quanta, 4 bytes output
    // per quanta for base64.
    var output = new $Array((string.length + 2) / 3 << 2);
    var outputIndex = 0;
    var position = 0;
    var map = i2c;
    var block, charCode;
    while (charAt(string, position) || (map = '=', position % 1)) {
      charCode = charCodeAt(string, position += 3 / 4);
      if (charCode > 0xFF) {
        throw new (getBuiltIn('DOMException'))('The string contains characters outside of the Latin1 range', 'InvalidCharacterError');
      }
      block = block << 8 | charCode;
      output[outputIndex++] = charAt(map, 63 & block >> 8 - position % 1 * 8);
    } return join(output, '');
  }
});


/***/ }),
/* 74 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $ = __webpack_require__(2);
var globalThis = __webpack_require__(3);
var getBuiltIn = __webpack_require__(23);
var postMessage = __webpack_require__(75);
var fails = __webpack_require__(6);
var create = __webpack_require__(78);
var getPrototypeOf = __webpack_require__(82);
var setPrototypeOf = __webpack_require__(84);
var createPropertyDescriptor = __webpack_require__(10);
var defineProperty = __webpack_require__(44).f;
var defineBuiltIn = __webpack_require__(47);
var defineBuiltInAccessor = __webpack_require__(88);
var hasOwn = __webpack_require__(24);
var anInstance = __webpack_require__(89);
var anObject = __webpack_require__(46);
var errorToString = __webpack_require__(90);
var normalizeStringArgument = __webpack_require__(91);
var DOMExceptionConstants = __webpack_require__(92);
var clearErrorStack = __webpack_require__(93);
var ERROR_STACK_INSTALLABLE = __webpack_require__(94);
var InternalStateModule = __webpack_require__(51);
var DESCRIPTORS = __webpack_require__(5);
var IS_PURE = __webpack_require__(27);

var DOM_EXCEPTION = 'DOMException';
var DATA_CLONE_ERR = 'DATA_CLONE_ERR';
var DATA_CLONE_ERROR = 'DataCloneError';
var Error = clearErrorStack.UnwrappedError || getBuiltIn('Error');
var isError = globalThis.Error && globalThis.Error.isError;
var USE_ERROR = !!(setPrototypeOf && isError && !isError.sham);
// NodeJS < 17.0 does not expose `DOMException` to global
var NativeDOMException = getBuiltIn(DOM_EXCEPTION) || (function () {
  try {
    // eslint-disable-next-line es/no-weak-map -- safe
    postMessage(new WeakMap());
  } catch (error) {
    if (error.name === DATA_CLONE_ERROR && error.code === 25) return error.constructor;
  }
})();
var NativeDOMExceptionPrototype = NativeDOMException && NativeDOMException.prototype;
var ErrorPrototype = Error.prototype;
var setInternalState = InternalStateModule.set;
var getInternalState = InternalStateModule.getterFor(DOM_EXCEPTION);

var codeFor = function (name) {
  return hasOwn(DOMExceptionConstants, name) && DOMExceptionConstants[name].m ? DOMExceptionConstants[name].c : 0;
};

var $DOMException = function DOMException() {
  anInstance(this, DOMExceptionPrototype);
  var argumentsLength = arguments.length;
  var message = normalizeStringArgument(argumentsLength < 1 ? undefined : arguments[0]);
  var name = normalizeStringArgument(argumentsLength < 2 ? undefined : arguments[1], 'Error');
  var code = codeFor(name);
  var that = USE_ERROR ? setPrototypeOf(new Error(), getPrototypeOf(this)) : this;
  setInternalState(that, {
    type: DOM_EXCEPTION,
    name: name,
    message: message,
    code: code
  });
  if (!DESCRIPTORS) {
    that.name = name;
    that.message = message;
    that.code = code;
  } else if (USE_ERROR && hasOwn(that, 'message')) {
    // Safari 5.1 creates an own `message` property on `new Error()` that shadows the prototype getter
    delete that.message;
  }
  if (ERROR_STACK_INSTALLABLE) {
    var error = new Error(message);
    error.name = name;
    // V8 5.4-11.4 formats the existing lazy `stack` on `defineProperty`, invoking subclass `name`/`message` getters
    if (USE_ERROR) delete that.stack;
    defineProperty(that, 'stack', createPropertyDescriptor(1, clearErrorStack(error.stack, 1, name + message)));
  }
  return that;
};

var DOMExceptionPrototype = $DOMException.prototype = create(ErrorPrototype);

var createGetterDescriptor = function (get) {
  return { enumerable: true, configurable: true, get: get };
};

var getterFor = function (key) {
  return createGetterDescriptor(function () {
    return getInternalState(this)[key];
  });
};

if (DESCRIPTORS) {
  // `DOMException.prototype.code` getter
  defineBuiltInAccessor(DOMExceptionPrototype, 'code', getterFor('code'));
  // `DOMException.prototype.message` getter
  defineBuiltInAccessor(DOMExceptionPrototype, 'message', getterFor('message'));
  // `DOMException.prototype.name` getter
  defineBuiltInAccessor(DOMExceptionPrototype, 'name', getterFor('name'));
}

defineProperty(DOMExceptionPrototype, 'constructor', createPropertyDescriptor(1, $DOMException));

// FF36- DOMException is a function, but can't be constructed
var INCORRECT_CONSTRUCTOR = fails(function () {
  return !(new NativeDOMException() instanceof Error);
});

// Safari 10.1 / Chrome 32- / IE8- DOMException.prototype.toString bugs
var INCORRECT_TO_STRING = INCORRECT_CONSTRUCTOR || fails(function () {
  return ErrorPrototype.toString !== errorToString || String(new NativeDOMException(1, 2)) !== '2: 1';
});

// Deno 1.6.3- DOMException.prototype.code just missed
var INCORRECT_CODE = INCORRECT_CONSTRUCTOR || fails(function () {
  return new NativeDOMException(1, DATA_CLONE_ERROR).code !== 25;
});

// Deno 1.6.3- DOMException constants just missed
var MISSED_CONSTANTS = INCORRECT_CONSTRUCTOR
  || NativeDOMException[DATA_CLONE_ERR] !== 25
  || NativeDOMExceptionPrototype[DATA_CLONE_ERR] !== 25;

var FORCED_CONSTRUCTOR = IS_PURE ? INCORRECT_TO_STRING || INCORRECT_CODE || MISSED_CONSTANTS : INCORRECT_CONSTRUCTOR;
// not read back from the global after the export: Safari 26 can still return the replaced native there
var PolyfilledDOMException = FORCED_CONSTRUCTOR ? $DOMException : NativeDOMException;

// `DOMException` constructor
// https://webidl.spec.whatwg.org/#idl-DOMException
$({ global: true, constructor: true, forced: FORCED_CONSTRUCTOR }, {
  DOMException: PolyfilledDOMException
});

var PolyfilledDOMExceptionPrototype = PolyfilledDOMException.prototype;

if (INCORRECT_TO_STRING && (IS_PURE || NativeDOMException === PolyfilledDOMException)) {
  defineBuiltIn(PolyfilledDOMExceptionPrototype, 'toString', errorToString);
}

if (INCORRECT_CODE && DESCRIPTORS && NativeDOMException === PolyfilledDOMException) {
  defineBuiltInAccessor(PolyfilledDOMExceptionPrototype, 'code', createGetterDescriptor(function () {
    return codeFor(anObject(this).name);
  }));
}

// `DOMException` constants
for (var key in DOMExceptionConstants) if (hasOwn(DOMExceptionConstants, key)) {
  var constant = DOMExceptionConstants[key];
  var constantName = constant.s;
  var descriptor = createPropertyDescriptor(6, constant.c);
  if (!hasOwn(PolyfilledDOMException, constantName)) {
    defineProperty(PolyfilledDOMException, constantName, descriptor);
  }
  if (!hasOwn(PolyfilledDOMExceptionPrototype, constantName)) {
    defineProperty(PolyfilledDOMExceptionPrototype, constantName, descriptor);
  }
}


/***/ }),
/* 75 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var globalThis = __webpack_require__(3);
var getBuiltInNodeModule = __webpack_require__(76);

var $MessageChannel = globalThis.MessageChannel;
var WorkerThreads;

// Node < 15 has it only in `worker_threads`
if (!$MessageChannel) {
  WorkerThreads = getBuiltInNodeModule('worker_threads');
  if (WorkerThreads) $MessageChannel = WorkerThreads.MessageChannel;
}

// a message nobody receives is held with its channel until the ports are closed,
// so each message goes through a fresh channel, closed right after it
module.exports = $MessageChannel && function (message, transfer) {
  var channel = new $MessageChannel();
  try {
    if (transfer) channel.port1.postMessage(message, transfer);
    else channel.port1.postMessage(message);
  } finally {
    channel.port1.close();
    channel.port2.close();
  }
};


/***/ }),
/* 76 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

/* global __webpack_require__ -- webpack */
var globalThis = __webpack_require__(3);
var call = __webpack_require__(7);
var IS_NODE = __webpack_require__(77);

module.exports = function (name) {
  if (IS_NODE) {
    try {
      return globalThis.process.getBuiltinModule(name);
    } catch (error) { /* empty */ }
    try {
      return globalThis.process.mainModule.require(name);
    } catch (error) { /* empty */ }
    try {
      // a CommonJS module imported from ESM has no `process.mainModule`
      // Referencing module here makes webpack 4 install accessors that IE8- cannot define.
      if (false) {}
    } catch (error) { /* empty */ }
    try {
      // old Node REPL and `node -e` have global `require`, but no `mainModule`
      // eslint-disable-next-line no-new-func -- safe
      return Function('return require("' + name + '")')();
    } catch (error) { /* empty */ }
  }
};


/***/ }),
/* 77 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var ENVIRONMENT = __webpack_require__(32);

module.exports = ENVIRONMENT === 'NODE';


/***/ }),
/* 78 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

/* global ActiveXObject -- old IE, WSH */
var anObject = __webpack_require__(46);
var definePropertiesModule = __webpack_require__(79);
var enumBugKeys = __webpack_require__(67);
var hiddenKeys = __webpack_require__(54);
var html = __webpack_require__(81);
var documentCreateElement = __webpack_require__(42);
var sharedKey = __webpack_require__(53);

var GT = '>';
var LT = '<';
var PROTOTYPE = 'prototype';
var SCRIPT = 'script';
var IE_PROTO = sharedKey('IE_PROTO');

var EmptyConstructor = function () { /* empty */ };

var scriptTag = function (content) {
  return LT + SCRIPT + GT + content + LT + '/' + SCRIPT + GT;
};

// Create object with fake `null` prototype: use ActiveX Object with cleared prototype
var NullProtoObjectViaActiveX = function (activeXDocument) {
  activeXDocument.write(scriptTag(''));
  activeXDocument.close();
  var temp = activeXDocument.parentWindow.Object;
  // eslint-disable-next-line no-useless-assignment -- avoid memory leak
  activeXDocument = null;
  return temp;
};

// Create object with fake `null` prototype: use iframe Object with cleared prototype
var NullProtoObjectViaIFrame = function () {
  // Thrash, waste and sodomy: IE GC bug
  var iframe = documentCreateElement('iframe');
  var JS = 'java' + SCRIPT + ':';
  var iframeDocument;
  iframe.style.display = 'none';
  html.appendChild(iframe);
  // https://github.com/zloirock/core-js/issues/475
  iframe.src = String(JS);
  iframeDocument = iframe.contentWindow.document;
  iframeDocument.open();
  iframeDocument.write(scriptTag('document.F=Object'));
  iframeDocument.close();
  return iframeDocument.F;
};

// Check for document.domain and active x support
// No need to use active x approach when document.domain is not set
// see https://github.com/es-shims/es5-shim/issues/150
// variation of https://github.com/es-shims/es5-shim/commit/4f738ac066346
// avoid IE GC bug
var activeXDocument;
var NullProtoObject = function () {
  try {
    activeXDocument = new ActiveXObject('htmlfile');
  } catch (error) { /* ignore */ }
  NullProtoObject = typeof document == 'undefined' || document.domain && activeXDocument
    ? NullProtoObjectViaActiveX(activeXDocument) // old IE, WSH
    : NullProtoObjectViaIFrame();
  var length = enumBugKeys.length;
  while (length--) delete NullProtoObject[PROTOTYPE][enumBugKeys[length]];
  return NullProtoObject();
};

hiddenKeys[IE_PROTO] = true;

// `Object.create` method
// https://tc39.es/ecma262/#sec-object.create
// eslint-disable-next-line es/no-object-create -- safe
module.exports = Object.create || function create(O, Properties) {
  var result;
  if (O !== null) {
    EmptyConstructor[PROTOTYPE] = anObject(O);
    result = new EmptyConstructor();
    EmptyConstructor[PROTOTYPE] = null;
    // add "__proto__" for Object.getPrototypeOf polyfill
    result[IE_PROTO] = O;
  } else result = NullProtoObject();
  return Properties === undefined ? result : definePropertiesModule.f(result, Properties);
};


/***/ }),
/* 79 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var V8_PROTOTYPE_DEFINE_BUG = __webpack_require__(45);
var definePropertyModule = __webpack_require__(44);
var anObject = __webpack_require__(46);
var toIndexedObject = __webpack_require__(11);
var objectKeys = __webpack_require__(80);

// `Object.defineProperties` method
// https://tc39.es/ecma262/#sec-object.defineproperties
// eslint-disable-next-line es/no-object-defineproperties -- safe
exports.f = DESCRIPTORS && !V8_PROTOTYPE_DEFINE_BUG ? Object.defineProperties : function defineProperties(O, Properties) {
  anObject(O);
  var props = toIndexedObject(Properties);
  var keys = objectKeys(Properties);
  var length = keys.length;
  var index = 0;
  var key;
  while (length > index) definePropertyModule.f(O, key = keys[index++], props[key]);
  return O;
};


/***/ }),
/* 80 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var internalObjectKeys = __webpack_require__(59);
var enumBugKeys = __webpack_require__(67);

// `Object.keys` method
// https://tc39.es/ecma262/#sec-object.keys
// Without descriptors, hidden metadata keys are enumerable, so do not reuse a pre-existing
// `Object.keys` (for example from another `core-js` copy or a third-party shim) that cannot hide ours.
// eslint-disable-next-line es/no-object-keys -- safe
module.exports = (DESCRIPTORS && Object.keys) || function keys(O) {
  return internalObjectKeys(O, enumBugKeys);
};


/***/ }),
/* 81 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var getBuiltIn = __webpack_require__(23);

module.exports = getBuiltIn('document', 'documentElement');


/***/ }),
/* 82 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var hasOwn = __webpack_require__(24);
var isCallable = __webpack_require__(14);
var toObject = __webpack_require__(12);
var sharedKey = __webpack_require__(53);
var CORRECT_PROTOTYPE_GETTER = __webpack_require__(83);

var IE_PROTO = sharedKey('IE_PROTO');
var $Object = Object;
var ObjectPrototype = $Object.prototype;

// `Object.getPrototypeOf` method
// https://tc39.es/ecma262/#sec-object.getprototypeof
// eslint-disable-next-line es/no-object-getprototypeof -- safe
module.exports = CORRECT_PROTOTYPE_GETTER ? $Object.getPrototypeOf : function (O) {
  var object = toObject(O);
  if (hasOwn(object, IE_PROTO)) return object[IE_PROTO];
  var constructor = object.constructor;
  if (isCallable(constructor) && object instanceof constructor) {
    return constructor.prototype;
  } return object instanceof $Object ? ObjectPrototype : null;
};


/***/ }),
/* 83 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var fails = __webpack_require__(6);

module.exports = !fails(function () {
  var F = function () { /* empty */ };
  F.prototype.constructor = null;
  // eslint-disable-next-line es/no-object-getprototypeof -- required for testing
  return Object.getPrototypeOf(new F()) !== F.prototype;
});


/***/ }),
/* 84 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

/* eslint-disable no-proto -- safe */
var uncurryThisAccessor = __webpack_require__(85);
var isObject = __webpack_require__(13);
var requireObjectCoercible = __webpack_require__(15);
var aPossiblePrototype = __webpack_require__(86);

// `Object.setPrototypeOf` method
// https://tc39.es/ecma262/#sec-object.setprototypeof
// Works with __proto__ only. Old v8 can't work with null proto objects.
// eslint-disable-next-line es/no-object-setprototypeof -- safe
module.exports = Object.setPrototypeOf || ('__proto__' in {} ? function () {
  var CORRECT_SETTER = false;
  var test = {};
  var setter;
  try {
    setter = uncurryThisAccessor(Object.prototype, '__proto__', 'set');
    setter(test, []);
    CORRECT_SETTER = test instanceof Array;
  } catch (error) { /* empty */ }
  return function setPrototypeOf(O, proto) {
    requireObjectCoercible(O);
    aPossiblePrototype(proto);
    if (!isObject(O)) return O;
    if (CORRECT_SETTER) setter(O, proto);
    else O.__proto__ = proto;
    return O;
  };
}() : undefined);


/***/ }),
/* 85 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var uncurryThis = __webpack_require__(18);
var aCallable = __webpack_require__(35);

module.exports = function (object, key, method) {
  try {
    // eslint-disable-next-line es/no-object-getownpropertydescriptor -- safe
    return uncurryThis(aCallable(Object.getOwnPropertyDescriptor(object, key)[method]));
  } catch (error) { /* empty */ }
};


/***/ }),
/* 86 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var isPossiblePrototype = __webpack_require__(87);

var $String = String;
var $TypeError = TypeError;

module.exports = function (argument) {
  if (isPossiblePrototype(argument)) return argument;
  throw new $TypeError("Can't set " + $String(argument) + ' as a prototype');
};


/***/ }),
/* 87 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var isObject = __webpack_require__(13);

module.exports = function (argument) {
  return isObject(argument) || argument === null;
};


/***/ }),
/* 88 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var makeBuiltIn = __webpack_require__(48);
var defineProperty = __webpack_require__(44);

module.exports = function (target, name, descriptor) {
  if (descriptor.get) makeBuiltIn(descriptor.get, name, { getter: true });
  if (descriptor.set) makeBuiltIn(descriptor.set, name, { setter: true });
  return defineProperty.f(target, name, descriptor);
};


/***/ }),
/* 89 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var isPrototypeOf = __webpack_require__(25);

var $TypeError = TypeError;

module.exports = function (it, Prototype) {
  if (isPrototypeOf(Prototype, it)) return it;
  throw new $TypeError('Incorrect invocation');
};


/***/ }),
/* 90 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var fails = __webpack_require__(6);
var anObject = __webpack_require__(46);
var normalizeStringArgument = __webpack_require__(91);

var nativeErrorToString = Error.prototype.toString;

var INCORRECT_TO_STRING = fails(function () {
  if (DESCRIPTORS) {
    // Chrome 32- incorrectly call accessor
    // eslint-disable-next-line es/no-object-create, es/no-object-defineproperty -- safe
    var object = Object.create(Object.defineProperty({}, 'name', { get: function () {
      return this === object;
    } }));
    if (nativeErrorToString.call(object) !== 'true') return true;
  }
  // FF10- does not properly handle non-strings
  return nativeErrorToString.call({ message: 1, name: 2 }) !== '2: 1'
    // IE8 does not properly handle defaults
    || nativeErrorToString.call({}) !== 'Error';
});

module.exports = INCORRECT_TO_STRING ? function toString() {
  var O = anObject(this);
  var name = normalizeStringArgument(O.name, 'Error');
  var message = normalizeStringArgument(O.message);
  return !name ? message : !message ? name : name + ': ' + message;
} : nativeErrorToString;


/***/ }),
/* 91 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var toString = __webpack_require__(70);

module.exports = function (argument, $default) {
  return argument === undefined ? arguments.length < 2 ? '' : $default : toString(argument);
};


/***/ }),
/* 92 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

module.exports = {
  IndexSizeError: { s: 'INDEX_SIZE_ERR', c: 1, m: 1 },
  DOMStringSizeError: { s: 'DOMSTRING_SIZE_ERR', c: 2, m: 0 },
  HierarchyRequestError: { s: 'HIERARCHY_REQUEST_ERR', c: 3, m: 1 },
  WrongDocumentError: { s: 'WRONG_DOCUMENT_ERR', c: 4, m: 1 },
  InvalidCharacterError: { s: 'INVALID_CHARACTER_ERR', c: 5, m: 1 },
  NoDataAllowedError: { s: 'NO_DATA_ALLOWED_ERR', c: 6, m: 0 },
  NoModificationAllowedError: { s: 'NO_MODIFICATION_ALLOWED_ERR', c: 7, m: 1 },
  NotFoundError: { s: 'NOT_FOUND_ERR', c: 8, m: 1 },
  NotSupportedError: { s: 'NOT_SUPPORTED_ERR', c: 9, m: 1 },
  InUseAttributeError: { s: 'INUSE_ATTRIBUTE_ERR', c: 10, m: 1 },
  InvalidStateError: { s: 'INVALID_STATE_ERR', c: 11, m: 1 },
  SyntaxError: { s: 'SYNTAX_ERR', c: 12, m: 1 },
  InvalidModificationError: { s: 'INVALID_MODIFICATION_ERR', c: 13, m: 1 },
  NamespaceError: { s: 'NAMESPACE_ERR', c: 14, m: 1 },
  InvalidAccessError: { s: 'INVALID_ACCESS_ERR', c: 15, m: 1 },
  ValidationError: { s: 'VALIDATION_ERR', c: 16, m: 0 },
  TypeMismatchError: { s: 'TYPE_MISMATCH_ERR', c: 17, m: 1 },
  SecurityError: { s: 'SECURITY_ERR', c: 18, m: 1 },
  NetworkError: { s: 'NETWORK_ERR', c: 19, m: 1 },
  AbortError: { s: 'ABORT_ERR', c: 20, m: 1 },
  URLMismatchError: { s: 'URL_MISMATCH_ERR', c: 21, m: 1 },
  QuotaExceededError: { s: 'QUOTA_EXCEEDED_ERR', c: 22, m: 1 },
  TimeoutError: { s: 'TIMEOUT_ERR', c: 23, m: 1 },
  InvalidNodeTypeError: { s: 'INVALID_NODE_TYPE_ERR', c: 24, m: 1 },
  DataCloneError: { s: 'DATA_CLONE_ERR', c: 25, m: 1 }
};


/***/ }),
/* 93 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var uncurryThis = __webpack_require__(18);

var $Error = Error;
var indexOf = uncurryThis(''.indexOf);
var replace = uncurryThis(''.replace);
var stringSlice = uncurryThis(''.slice);

var TEST = (function (arg) { return String(new $Error(arg).stack); })('zxcasd');
// eslint-disable-next-line redos/no-vulnerable -- safe
var V8_OR_CHAKRA_STACK_ENTRY = /\n\s*at [^:]*:[^\n]*/;
var IS_V8_OR_CHAKRA_STACK = V8_OR_CHAKRA_STACK_ENTRY.test(TEST);
// Rhino has similar stack frames but no header.
var HAS_STACK_HEADER = indexOf(TEST, 'zxcasd') !== -1;

module.exports = function (stack, dropEntries, header) {
  if (IS_V8_OR_CHAKRA_STACK && typeof stack == 'string' && !$Error.prepareStackTrace) {
    // Lines in the exception name or message can look like stack frames.
    var index = -1;
    var start = 0;
    if (header && HAS_STACK_HEADER) while ((index = indexOf(header, '\n', index + 1)) !== -1) {
      start = indexOf(stack, '\n', start) + 1;
      if (!start) return stack;
    }
    var frames = start ? stringSlice(stack, start) : stack;
    while (dropEntries--) frames = replace(frames, V8_OR_CHAKRA_STACK_ENTRY, '');
    return start ? stringSlice(stack, 0, start) + frames : frames;
  } return stack;
};

// Without captureStackTrace the cause wrapper formats the stack before DOMException can set the name.
module.exports.UnwrappedError = $Error.captureStackTrace ? undefined : $Error;


/***/ }),
/* 94 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var fails = __webpack_require__(6);
var createPropertyDescriptor = __webpack_require__(10);

module.exports = !fails(function () {
  var error = new Error('a');
  if (!('stack' in error)) return true;
  // eslint-disable-next-line es/no-object-defineproperty -- safe
  Object.defineProperty(error, 'stack', createPropertyDescriptor(1, 7));
  return error.stack !== 7;
});


/***/ }),
/* 95 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// TODO: Remove this module from `core-js@4` since it's replaced to module below
__webpack_require__(96);


/***/ }),
/* 96 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $ = __webpack_require__(2);
var DESCRIPTORS = __webpack_require__(5);
var fails = __webpack_require__(6);
var USE_NATIVE_URL = __webpack_require__(97);
var ENVIRONMENT = __webpack_require__(32);
var globalThis = __webpack_require__(3);
var bind = __webpack_require__(98);
var uncurryThis = __webpack_require__(18);
var uncurryThisAccessor = __webpack_require__(85);
var defineBuiltIn = __webpack_require__(47);
var defineBuiltInAccessor = __webpack_require__(88);
var anInstance = __webpack_require__(89);
var hasOwn = __webpack_require__(24);
var assign = __webpack_require__(100);
var getPrototypeOf = __webpack_require__(82);
var setPrototypeOf = __webpack_require__(84);
var arraySlice = __webpack_require__(103);
var multibyte = __webpack_require__(104);
var domainToASCII = __webpack_require__(105);
var percentCoding = __webpack_require__(118);
var $toString = __webpack_require__(70);
var toUSVString = __webpack_require__(120);
var setToStringTag = __webpack_require__(122);
var validateArgumentsLength = __webpack_require__(71);
var URLSearchParamsState = __webpack_require__(123);
var InternalStateModule = __webpack_require__(51);

var setInternalState = InternalStateModule.set;
var hasInternalState = InternalStateModule.has;
var getInternalURLState = InternalStateModule.getterFor('URL');
var percentDecode = percentCoding.decode;
var percentEncode = percentCoding.encode;
var codeAt = multibyte.codeAt;
var charAtMultibyte = multibyte.charAt;

var NativeURL = globalThis.URL;
var NativeURLPrototype = NativeURL && NativeURL.prototype;
var TypeError = globalThis.TypeError;
var parseInt = globalThis.parseInt;
var floor = Math.floor;
var pow = Math.pow;
var charAt = uncurryThis(''.charAt);
var exec = uncurryThis(/./.exec);
var join = uncurryThis([].join);
var numberToString = uncurryThis(1.1.toString);
var pop = uncurryThis([].pop);
var push = uncurryThis([].push);
var replace = uncurryThis(''.replace);
var split = uncurryThis(''.split);
var stringSlice = uncurryThis(''.slice);
var toLowerCase = uncurryThis(''.toLowerCase);
var unshift = uncurryThis([].unshift);

var INVALID_AUTHORITY = 'Invalid authority';
var INVALID_SCHEME = 'Invalid scheme';
var INVALID_HOST = 'Invalid host';
var INVALID_PORT = 'Invalid port';

var ALPHA = /[a-z]/i;
var ALPHANUMERIC_PLUS_MINUS_DOT = /[\d+\-.a-z]/i;
var DIGIT = /\d/;
var HEX_START = /^0x/i;
var OCT = /^[0-7]+$/;
var DEC = /^\d+$/;
var HEX = /^[\da-f]+$/i;
/* eslint-disable regexp/no-control-character -- safe */
// https://url.spec.whatwg.org/#forbidden-domain-code-point
var FORBIDDEN_DOMAIN_CODE_POINT = /[\u0000-\u0020#%/:<>?@[\\\]^|\u007F]/;
// https://url.spec.whatwg.org/#forbidden-host-code-point
var FORBIDDEN_HOST_CODE_POINT = /[\0\t\n\r #/:<>?@[\\\]^|]/;
var LEADING_C0_CONTROL_OR_SPACE = /^[\u0000-\u0020]+/;
var TRAILING_C0_CONTROL_OR_SPACE = /(^|[^\u0000-\u0020])[\u0000-\u0020]+$/;
var TAB_AND_NEW_LINE = /[\t\n\r]/g;
/* eslint-enable regexp/no-control-character -- safe */
// eslint-disable-next-line no-unassigned-vars -- expected `undefined` value
var EOF;

// the state of the native object for a URL that the native parser rejects
var NATIVE_FALLBACK = 'about:blank';
// Deno, Bun and Node take only native `URL` objects in their APIs: some of them look for the native prototype
// in the prototype chain of an object, some read the internal state of a native object. There, an instance is
// a native object that inherits from the polyfill and whose internal state follows the state of the polyfill.
// Browsers have no APIs that tell a native `URL` object from any other one.
var nativeSetHref = setPrototypeOf && (ENVIRONMENT === 'DENO' || ENVIRONMENT === 'BUN' || ENVIRONMENT === 'NODE') && !fails(function () {
  // an object with an internal state is an instance of the polyfill of another copy of core-js
  return hasInternalState(new NativeURL(NATIVE_FALLBACK));
}) && uncurryThisAccessor(NativeURLPrototype, 'href', 'set');

var stringToCodePoints = function (string) {
  var result = [];
  var index = 0;
  var chr;
  while (index < string.length) {
    chr = charAtMultibyte(string, index);
    push(result, chr);
    index += chr.length;
  }
  return result;
};

// https://url.spec.whatwg.org/#ends-in-a-number-checker
var endsInNumber = function (input) {
  var parts = split(input, '.');
  var last, hexPart;
  if (parts[parts.length - 1] === '') {
    if (parts.length === 1) return false;
    parts.length--;
  }
  last = parts[parts.length - 1];
  if (exec(DEC, last)) return true;
  if (exec(HEX_START, last)) {
    hexPart = stringSlice(last, 2);
    return hexPart === '' || !!exec(HEX, hexPart);
  }
  return false;
};

// https://url.spec.whatwg.org/#concept-ipv4-parser
var parseIPv4 = function (input) {
  var parts = split(input, '.');
  var partsLength, numbers, index, part, radix, number, ipv4;
  if (parts.length && parts[parts.length - 1] === '') {
    parts.length--;
  }
  partsLength = parts.length;
  if (partsLength > 4) return null;
  numbers = [];
  for (index = 0; index < partsLength; index++) {
    part = parts[index];
    if (part === '') return null;
    radix = 10;
    if (part.length > 1 && charAt(part, 0) === '0') {
      radix = exec(HEX_START, part) ? 16 : 8;
      part = stringSlice(part, radix === 8 ? 1 : 2);
    }
    if (part === '') {
      number = 0;
    } else {
      if (!exec(radix === 10 ? DEC : radix === 8 ? OCT : HEX, part)) return null;
      number = parseInt(part, radix);
    }
    push(numbers, number);
  }
  for (index = 0; index < partsLength; index++) {
    number = numbers[index];
    if (index === partsLength - 1) {
      if (number >= pow(256, 5 - partsLength)) return null;
    } else if (number > 255) return null;
  }
  ipv4 = pop(numbers);
  for (index = 0; index < numbers.length; index++) {
    ipv4 += numbers[index] * pow(256, 3 - index);
  }
  return ipv4;
};

// https://url.spec.whatwg.org/#concept-ipv6-parser
// eslint-disable-next-line max-statements -- TODO
var parseIPv6 = function (input) {
  var address = [0, 0, 0, 0, 0, 0, 0, 0];
  var pieceIndex = 0;
  var compress = null;
  var pointer = 0;
  var value, length, numbersSeen, ipv4Piece, number, swaps, swap;

  var chr = function () {
    return charAt(input, pointer);
  };

  if (chr() === ':') {
    if (charAt(input, 1) !== ':') return;
    pointer += 2;
    pieceIndex++;
    compress = pieceIndex;
  }
  while (chr()) {
    if (pieceIndex === 8) return;
    if (chr() === ':') {
      if (compress !== null) return;
      pointer++;
      pieceIndex++;
      compress = pieceIndex;
      continue;
    }
    value = length = 0;
    while (length < 4 && exec(HEX, chr())) {
      value = value * 16 + parseInt(chr(), 16);
      pointer++;
      length++;
    }
    if (chr() === '.') {
      if (length === 0) return;
      pointer -= length;
      if (pieceIndex > 6) return;
      numbersSeen = 0;
      while (chr()) {
        ipv4Piece = null;
        if (numbersSeen > 0) {
          if (chr() === '.' && numbersSeen < 4) pointer++;
          else return;
        }
        if (!exec(DIGIT, chr())) return;
        while (exec(DIGIT, chr())) {
          number = parseInt(chr(), 10);
          if (ipv4Piece === null) ipv4Piece = number;
          else if (ipv4Piece === 0) return;
          else ipv4Piece = ipv4Piece * 10 + number;
          if (ipv4Piece > 255) return;
          pointer++;
        }
        address[pieceIndex] = address[pieceIndex] * 256 + ipv4Piece;
        numbersSeen++;
        if (numbersSeen === 2 || numbersSeen === 4) pieceIndex++;
      }
      if (numbersSeen !== 4) return;
      break;
    }
    if (chr() === ':') {
      pointer++;
      if (!chr()) return;
    } else if (chr()) return;
    address[pieceIndex++] = value;
  }
  if (compress !== null) {
    swaps = pieceIndex - compress;
    pieceIndex = 7;
    while (pieceIndex !== 0 && swaps > 0) {
      swap = address[pieceIndex];
      address[pieceIndex--] = address[compress + swaps - 1];
      address[compress + --swaps] = swap;
    }
  } else if (pieceIndex !== 8) return;
  return address;
};

var findLongestZeroSequence = function (ipv6) {
  var maxIndex = null;
  var maxLength = 1;
  var currStart = null;
  var currLength = 0;
  var index = 0;
  for (; index < 8; index++) {
    if (ipv6[index] !== 0) {
      if (currLength > maxLength) {
        maxIndex = currStart;
        maxLength = currLength;
      }
      currStart = null;
      currLength = 0;
    } else {
      if (currStart === null) currStart = index;
      ++currLength;
    }
  }
  return currLength > maxLength ? currStart : maxIndex;
};

// https://url.spec.whatwg.org/#host-serializing
var serializeHost = function (host) {
  var result, index, compress, ignore0;

  // ipv4
  if (typeof host == 'number') {
    result = [];
    for (index = 0; index < 4; index++) {
      unshift(result, host % 256);
      host = floor(host / 256);
    }
    return join(result, '.');
  }

  // ipv6
  if (typeof host == 'object') {
    result = '';
    compress = findLongestZeroSequence(host);
    for (index = 0; index < 8; index++) {
      if (ignore0 && host[index] === 0) continue;
      if (ignore0) ignore0 = false;
      if (compress === index) {
        result += index ? ':' : '::';
        ignore0 = true;
      } else {
        result += numberToString(host[index], 16);
        if (index < 7) result += ':';
      }
    }
    return '[' + result + ']';
  }

  return host;
};

// https://url.spec.whatwg.org/#c0-control-percent-encode-set
// empty because the set is the code points outside U+0020..U+007E, which the range
// check below already covers; the sets extending it only add code points inside it
var C0ControlPercentEncodeSet = {};
var queryPercentEncodeSet = assign({}, C0ControlPercentEncodeSet, { ' ': 1, '"': 1, '#': 1, '<': 1, '>': 1 });
var specialQueryPercentEncodeSet = assign({}, queryPercentEncodeSet, { "'": 1 });
var fragmentPercentEncodeSet = assign({}, C0ControlPercentEncodeSet, { ' ': 1, '"': 1, '<': 1, '>': 1, '`': 1 });
var pathPercentEncodeSet = assign({}, fragmentPercentEncodeSet, { '#': 1, '?': 1, '{': 1, '}': 1, '^': 1 });
var userinfoPercentEncodeSet = assign(
  {},
  pathPercentEncodeSet,
  { '/': 1, ':': 1, ';': 1, '=': 1, '@': 1, '[': 1, '\\': 1, ']': 1, '^': 1, '|': 1 }
);

// https://url.spec.whatwg.org/#string-utf-8-percent-encode
var utf8PercentEncode = function (chr, set) {
  var code = codeAt(chr, 0);
  // percent-encoding leaves ' alone, but it belongs to the special-query percent-encode set
  return code >= 0x20 && code < 0x7F && !hasOwn(set, chr) ? chr : chr === "'" && hasOwn(set, chr) ? '%27' : percentEncode(chr);
};

// https://url.spec.whatwg.org/#special-scheme
var specialSchemes = {
  ftp: 21,
  file: null,
  http: 80,
  https: 443,
  ws: 80,
  wss: 443
};

// https://url.spec.whatwg.org/#windows-drive-letter
var isWindowsDriveLetter = function (string, normalized) {
  var second;
  return string.length === 2 && exec(ALPHA, charAt(string, 0))
    && ((second = charAt(string, 1)) === ':' || (!normalized && second === '|'));
};

// https://url.spec.whatwg.org/#start-with-a-windows-drive-letter
var startsWithWindowsDriveLetter = function (string) {
  var third;
  return string.length > 1 && isWindowsDriveLetter(stringSlice(string, 0, 2)) && (
    string.length === 2 ||
    ((third = charAt(string, 2)) === '/' || third === '\\' || third === '?' || third === '#')
  );
};

// https://url.spec.whatwg.org/#single-dot-path-segment
var isSingleDot = function (segment) {
  return segment === '.' || toLowerCase(segment) === '%2e';
};

// https://url.spec.whatwg.org/#double-dot-path-segment
var isDoubleDot = function (segment) {
  segment = toLowerCase(segment);
  return segment === '..' || segment === '%2e.' || segment === '.%2e' || segment === '%2e%2e';
};

// States:
var SCHEME_START = {};
var SCHEME = {};
var NO_SCHEME = {};
var SPECIAL_RELATIVE_OR_AUTHORITY = {};
var PATH_OR_AUTHORITY = {};
var RELATIVE = {};
var RELATIVE_SLASH = {};
var SPECIAL_AUTHORITY_SLASHES = {};
var SPECIAL_AUTHORITY_IGNORE_SLASHES = {};
var AUTHORITY = {};
var HOST = {};
var HOSTNAME = {};
var PORT = {};
var FILE = {};
var FILE_SLASH = {};
var FILE_HOST = {};
var PATH_START = {};
var PATH = {};
var CANNOT_BE_A_BASE_URL_PATH = {};
var QUERY = {};
var FRAGMENT = {};

var URLState = function (url, parseOnly, base) {
  var urlString = $toString(url);
  var baseState, failure, searchParams;
  if (parseOnly) {
    failure = this.parse(urlString);
    if (failure) throw new TypeError(failure);
    this.searchParams = null;
  } else {
    if (base !== undefined) baseState = new URLState(base, true);
    failure = this.parse(urlString, null, baseState);
    if (failure) throw new TypeError(failure);
    searchParams = new URLSearchParamsState();
    searchParams.bindURL(this);
    this.searchParams = searchParams;
  }
};

URLState.prototype = {
  type: 'URL',
  // https://url.spec.whatwg.org/#url-parsing
  // eslint-disable-next-line max-statements -- TODO
  parse: function (input, stateOverride, base) {
    var url = this;
    var state = stateOverride || SCHEME_START;
    var pointer = 0;
    var buffer = '';
    var seenAt = false;
    var seenBracket = false;
    var seenPasswordToken = false;
    var codePoints, chr, bufferCodePoints, failure;

    // Normalize lone surrogates before removing tabs and newlines can join them.
    input = toUSVString(input);

    if (!stateOverride) {
      url.scheme = '';
      url.username = '';
      url.password = '';
      url.host = null;
      url.port = null;
      url.path = [];
      url.query = null;
      url.fragment = null;
      url.cannotBeABaseURL = false;
      input = replace(input, LEADING_C0_CONTROL_OR_SPACE, '');
      input = replace(input, TRAILING_C0_CONTROL_OR_SPACE, '$1');
    }

    input = replace(input, TAB_AND_NEW_LINE, '');

    codePoints = stringToCodePoints(input);

    while (pointer <= codePoints.length) {
      chr = codePoints[pointer];
      switch (state) {
        case SCHEME_START:
          if (chr && exec(ALPHA, chr)) {
            buffer += toLowerCase(chr);
            state = SCHEME;
          } else if (!stateOverride) {
            state = NO_SCHEME;
            continue;
          } else return INVALID_SCHEME;
          break;

        case SCHEME:
          if (chr && exec(ALPHANUMERIC_PLUS_MINUS_DOT, chr)) {
            buffer += toLowerCase(chr);
          } else if (chr === ':') {
            if (stateOverride && (
              (url.isSpecial() !== hasOwn(specialSchemes, buffer)) ||
              (buffer === 'file' && (url.includesCredentials() || url.port !== null)) ||
              (url.scheme === 'file' && url.host === '')
            )) return;
            url.scheme = buffer;
            if (stateOverride) {
              if (url.isSpecial() && specialSchemes[url.scheme] === url.port) url.port = null;
              return;
            }
            buffer = '';
            if (url.scheme === 'file') {
              state = FILE;
            } else if (url.isSpecial() && base && base.scheme === url.scheme) {
              state = SPECIAL_RELATIVE_OR_AUTHORITY;
            } else if (url.isSpecial()) {
              state = SPECIAL_AUTHORITY_SLASHES;
            } else if (codePoints[pointer + 1] === '/') {
              state = PATH_OR_AUTHORITY;
              pointer++;
            } else {
              url.cannotBeABaseURL = true;
              push(url.path, '');
              state = CANNOT_BE_A_BASE_URL_PATH;
            }
          } else if (!stateOverride) {
            buffer = '';
            state = NO_SCHEME;
            pointer = 0;
            continue;
          } else return INVALID_SCHEME;
          break;

        case NO_SCHEME:
          if (!base || (base.cannotBeABaseURL && chr !== '#')) return INVALID_SCHEME;
          if (base.cannotBeABaseURL && chr === '#') {
            url.scheme = base.scheme;
            url.path = arraySlice(base.path);
            url.query = base.query;
            url.fragment = '';
            url.cannotBeABaseURL = true;
            state = FRAGMENT;
            break;
          }
          state = base.scheme === 'file' ? FILE : RELATIVE;
          continue;

        case SPECIAL_RELATIVE_OR_AUTHORITY:
          if (chr === '/' && codePoints[pointer + 1] === '/') {
            state = SPECIAL_AUTHORITY_IGNORE_SLASHES;
            pointer++;
          } else {
            state = RELATIVE;
            continue;
          } break;

        case PATH_OR_AUTHORITY:
          if (chr === '/') {
            state = AUTHORITY;
            break;
          }
          state = PATH;
          continue;

        case RELATIVE:
          url.scheme = base.scheme;
          if (chr === EOF) {
            url.username = base.username;
            url.password = base.password;
            url.host = base.host;
            url.port = base.port;
            url.path = arraySlice(base.path);
            url.query = base.query;
          } else if (chr === '/' || (chr === '\\' && url.isSpecial())) {
            state = RELATIVE_SLASH;
          } else if (chr === '?') {
            url.username = base.username;
            url.password = base.password;
            url.host = base.host;
            url.port = base.port;
            url.path = arraySlice(base.path);
            url.query = '';
            state = QUERY;
          } else if (chr === '#') {
            url.username = base.username;
            url.password = base.password;
            url.host = base.host;
            url.port = base.port;
            url.path = arraySlice(base.path);
            url.query = base.query;
            url.fragment = '';
            state = FRAGMENT;
          } else {
            url.username = base.username;
            url.password = base.password;
            url.host = base.host;
            url.port = base.port;
            url.path = arraySlice(base.path);
            if (url.path.length) url.path.length--;
            state = PATH;
            continue;
          } break;

        case RELATIVE_SLASH:
          if (url.isSpecial() && (chr === '/' || chr === '\\')) {
            state = SPECIAL_AUTHORITY_IGNORE_SLASHES;
          } else if (chr === '/') {
            state = AUTHORITY;
          } else {
            url.username = base.username;
            url.password = base.password;
            url.host = base.host;
            url.port = base.port;
            state = PATH;
            continue;
          } break;

        case SPECIAL_AUTHORITY_SLASHES:
          state = SPECIAL_AUTHORITY_IGNORE_SLASHES;
          if (chr !== '/' || codePoints[pointer + 1] !== '/') continue;
          pointer++;
          break;

        case SPECIAL_AUTHORITY_IGNORE_SLASHES:
          if (chr !== '/' && chr !== '\\') {
            state = AUTHORITY;
            continue;
          } break;

        case AUTHORITY:
          if (chr === '@') {
            if (seenAt) buffer = '%40' + buffer;
            seenAt = true;
            bufferCodePoints = stringToCodePoints(buffer);
            for (var i = 0; i < bufferCodePoints.length; i++) {
              var codePoint = bufferCodePoints[i];
              if (codePoint === ':' && !seenPasswordToken) {
                seenPasswordToken = true;
                continue;
              }
              var encodedCodePoints = utf8PercentEncode(codePoint, userinfoPercentEncodeSet);
              if (seenPasswordToken) url.password += encodedCodePoints;
              else url.username += encodedCodePoints;
            }
            buffer = '';
          } else if (
            chr === EOF || chr === '/' || chr === '?' || chr === '#' ||
            (chr === '\\' && url.isSpecial())
          ) {
            if (seenAt && buffer === '') return INVALID_AUTHORITY;
            pointer -= stringToCodePoints(buffer).length + 1;
            buffer = '';
            state = HOST;
          } else buffer += chr;
          break;

        case HOST:
        case HOSTNAME:
          if (stateOverride && url.scheme === 'file') {
            state = FILE_HOST;
            continue;
          }
          if (chr === ':' && !seenBracket) {
            if (buffer === '') return INVALID_HOST;
            if (stateOverride === HOSTNAME) return;
            failure = url.parseHost(buffer);
            if (failure) return failure;
            buffer = '';
            state = PORT;
          } else if (
            chr === EOF || chr === '/' || chr === '?' || chr === '#' ||
            (chr === '\\' && url.isSpecial())
          ) {
            if (url.isSpecial() && buffer === '') return INVALID_HOST;
            if (stateOverride && buffer === '' && (url.includesCredentials() || url.port !== null)) return;
            failure = url.parseHost(buffer);
            if (failure) return failure;
            buffer = '';
            state = PATH_START;
            if (stateOverride) return;
            continue;
          } else {
            if (chr === '[') seenBracket = true;
            else if (chr === ']') seenBracket = false;
            buffer += chr;
          } break;

        case PORT:
          if (exec(DIGIT, chr)) {
            buffer += chr;
          } else if (
            chr === EOF || chr === '/' || chr === '?' || chr === '#' ||
            (chr === '\\' && url.isSpecial()) ||
            stateOverride
          ) {
            if (buffer !== '') {
              var port = parseInt(buffer, 10);
              if (port > 0xFFFF) return INVALID_PORT;
              url.port = (url.isSpecial() && port === specialSchemes[url.scheme]) ? null : port;
              buffer = '';
            }
            if (stateOverride) return;
            state = PATH_START;
            continue;
          } else return INVALID_PORT;
          break;

        case FILE:
          url.scheme = 'file';
          url.host = '';
          if (chr === '/' || chr === '\\') state = FILE_SLASH;
          else if (base && base.scheme === 'file') {
            switch (chr) {
              case EOF:
                url.host = base.host;
                url.path = arraySlice(base.path);
                url.query = base.query;
                break;
              case '?':
                url.host = base.host;
                url.path = arraySlice(base.path);
                url.query = '';
                state = QUERY;
                break;
              case '#':
                url.host = base.host;
                url.path = arraySlice(base.path);
                url.query = base.query;
                url.fragment = '';
                state = FRAGMENT;
                break;
              default:
                url.host = base.host;
                if (!startsWithWindowsDriveLetter(join(arraySlice(codePoints, pointer), ''))) {
                  url.path = arraySlice(base.path);
                  url.shortenPath();
                }
                state = PATH;
                continue;
            }
          } else {
            state = PATH;
            continue;
          } break;

        case FILE_SLASH:
          if (chr === '/' || chr === '\\') {
            state = FILE_HOST;
            break;
          }
          if (base && base.scheme === 'file') {
            url.host = base.host;
            if (!startsWithWindowsDriveLetter(join(arraySlice(codePoints, pointer), ''))
              && isWindowsDriveLetter(base.path[0], true)) push(url.path, base.path[0]);
          }
          state = PATH;
          continue;

        case FILE_HOST:
          if (chr === EOF || chr === '/' || chr === '\\' || chr === '?' || chr === '#') {
            if (!stateOverride && isWindowsDriveLetter(buffer)) {
              state = PATH;
            } else if (buffer === '') {
              url.host = '';
              if (stateOverride) return;
              state = PATH_START;
            } else {
              failure = url.parseHost(buffer);
              if (failure) return failure;
              if (url.host === 'localhost') url.host = '';
              if (stateOverride) return;
              buffer = '';
              state = PATH_START;
            } continue;
          }
          buffer += chr;
          break;

        case PATH_START:
          if (url.isSpecial()) {
            state = PATH;
            if (chr !== '/' && chr !== '\\') continue;
          } else if (!stateOverride && chr === '?') {
            url.query = '';
            state = QUERY;
          } else if (!stateOverride && chr === '#') {
            url.fragment = '';
            state = FRAGMENT;
          } else if (chr !== EOF) {
            state = PATH;
            if (chr !== '/') continue;
          } else if (stateOverride && url.host === null) {
            push(url.path, '');
          } break;

        case PATH:
          if (
            chr === EOF || chr === '/' ||
            (chr === '\\' && url.isSpecial()) ||
            (!stateOverride && (chr === '?' || chr === '#'))
          ) {
            if (isDoubleDot(buffer)) {
              url.shortenPath();
              if (chr !== '/' && !(chr === '\\' && url.isSpecial())) {
                push(url.path, '');
              }
            } else if (isSingleDot(buffer)) {
              if (chr !== '/' && !(chr === '\\' && url.isSpecial())) {
                push(url.path, '');
              }
            } else {
              if (url.scheme === 'file' && !url.path.length && isWindowsDriveLetter(buffer)) {
                buffer = charAt(buffer, 0) + ':'; // normalize windows drive letter
              }
              push(url.path, buffer);
            }
            buffer = '';
            if (chr === '?') {
              url.query = '';
              state = QUERY;
            } else if (chr === '#') {
              url.fragment = '';
              state = FRAGMENT;
            }
          } else {
            buffer += utf8PercentEncode(chr, pathPercentEncodeSet);
          } break;

        case CANNOT_BE_A_BASE_URL_PATH:
          if (chr === '?') {
            url.query = '';
            state = QUERY;
          } else if (chr === '#') {
            url.fragment = '';
            state = FRAGMENT;
          } else if (chr !== EOF) {
            if (chr === ' ') {
              url.path[0] += codePoints[pointer + 1] === '?' || codePoints[pointer + 1] === '#' ? '%20' : ' ';
            } else {
              url.path[0] += utf8PercentEncode(chr, C0ControlPercentEncodeSet);
            }
          } break;

        case QUERY:
          if (!stateOverride && chr === '#') {
            url.fragment = '';
            state = FRAGMENT;
          } else if (chr !== EOF) {
            url.query += utf8PercentEncode(chr, url.isSpecial() ? specialQueryPercentEncodeSet : queryPercentEncodeSet);
          } break;

        case FRAGMENT:
          if (chr !== EOF) url.fragment += utf8PercentEncode(chr, fragmentPercentEncodeSet);
          break;
      }

      pointer++;
    }
  },
  // https://url.spec.whatwg.org/#host-parsing
  parseHost: function (input) {
    var result, codePoints, index;
    if (charAt(input, 0) === '[') {
      if (charAt(input, input.length - 1) !== ']') return INVALID_HOST;
      result = parseIPv6(stringSlice(input, 1, -1));
      if (!result) return INVALID_HOST;
      this.host = result;
    // opaque host
    } else if (!this.isSpecial()) {
      if (exec(FORBIDDEN_HOST_CODE_POINT, input)) return INVALID_HOST;
      result = '';
      codePoints = stringToCodePoints(input);
      for (index = 0; index < codePoints.length; index++) {
        result += utf8PercentEncode(codePoints[index], C0ControlPercentEncodeSet);
      }
      this.host = result;
    } else {
      input = domainToASCII(percentDecode(input));
      if (input === null || exec(FORBIDDEN_DOMAIN_CODE_POINT, input)) return INVALID_HOST;
      if (endsInNumber(input)) {
        result = parseIPv4(input);
        if (result === null) return INVALID_HOST;
        this.host = result;
      } else {
        this.host = input;
      }
    }
  },
  // https://url.spec.whatwg.org/#cannot-have-a-username-password-port
  cannotHaveUsernamePasswordPort: function () {
    return this.host === null || this.host === '' || this.cannotBeABaseURL || this.scheme === 'file';
  },
  // https://url.spec.whatwg.org/#include-credentials
  includesCredentials: function () {
    return this.username !== '' || this.password !== '';
  },
  // https://url.spec.whatwg.org/#is-special
  isSpecial: function () {
    return hasOwn(specialSchemes, this.scheme);
  },
  // https://url.spec.whatwg.org/#shorten-a-urls-path
  shortenPath: function () {
    var path = this.path;
    var pathSize = path.length;
    if (pathSize && (this.scheme !== 'file' || pathSize !== 1 || !isWindowsDriveLetter(path[0], true))) {
      path.length--;
    }
  },
  // https://url.spec.whatwg.org/#concept-url-serializer
  serialize: function () {
    var url = this;
    var scheme = url.scheme;
    var username = url.username;
    var password = url.password;
    var host = url.host;
    var port = url.port;
    var path = url.path;
    var query = url.query;
    var fragment = url.fragment;
    var output = scheme + ':';
    if (host !== null) {
      output += '//';
      if (url.includesCredentials()) {
        output += username + (password ? ':' + password : '') + '@';
      }
      output += serializeHost(host);
      if (port !== null) output += ':' + port;
    }
    if (host === null && !url.cannotBeABaseURL && path.length > 1 && path[0] === '') output += '/.';
    output += url.cannotBeABaseURL ? path[0] : path.length ? '/' + join(path, '/') : '';
    if (query !== null) output += '?' + query;
    if (fragment !== null) output += '#' + fragment;
    return output;
  },
  // https://url.spec.whatwg.org/#dom-url-href
  setHref: function (href) {
    var state = new URLState(href, true);
    state.searchParams = this.searchParams;
    assign(this, state);
    this.searchParams.update();
  },
  // https://url.spec.whatwg.org/#dom-url-origin
  getOrigin: function () {
    var scheme = this.scheme;
    var port = this.port;
    if (scheme === 'blob') try {
      var pathURL = new URLState(this.getPathname(), true);
      var $scheme = pathURL.scheme;
      return $scheme === 'http' || $scheme === 'https' || $scheme === 'file'
        ? pathURL.getOrigin() : 'null';
    } catch (error) {
      return 'null';
    }
    if (scheme === 'file' || !this.isSpecial()) return 'null';
    return scheme + '://' + serializeHost(this.host) + (port !== null ? ':' + port : '');
  },
  // https://url.spec.whatwg.org/#dom-url-protocol
  getProtocol: function () {
    return this.scheme + ':';
  },
  setProtocol: function (protocol) {
    this.parse($toString(protocol) + ':', SCHEME_START);
  },
  // https://url.spec.whatwg.org/#dom-url-username
  getUsername: function () {
    return this.username;
  },
  setUsername: function (username) {
    var codePoints = stringToCodePoints($toString(username));
    if (this.cannotHaveUsernamePasswordPort()) return;
    this.username = '';
    for (var i = 0; i < codePoints.length; i++) {
      this.username += utf8PercentEncode(codePoints[i], userinfoPercentEncodeSet);
    }
  },
  // https://url.spec.whatwg.org/#dom-url-password
  getPassword: function () {
    return this.password;
  },
  setPassword: function (password) {
    var codePoints = stringToCodePoints($toString(password));
    if (this.cannotHaveUsernamePasswordPort()) return;
    this.password = '';
    for (var i = 0; i < codePoints.length; i++) {
      this.password += utf8PercentEncode(codePoints[i], userinfoPercentEncodeSet);
    }
  },
  // https://url.spec.whatwg.org/#dom-url-host
  getHost: function () {
    var host = this.host;
    var port = this.port;
    return host === null ? ''
      : port === null ? serializeHost(host)
      : serializeHost(host) + ':' + port;
  },
  setHost: function (host) {
    if (this.cannotBeABaseURL) return;
    this.parse(host, HOST);
  },
  // https://url.spec.whatwg.org/#dom-url-hostname
  getHostname: function () {
    var host = this.host;
    return host === null ? '' : serializeHost(host);
  },
  setHostname: function (hostname) {
    if (this.cannotBeABaseURL) return;
    this.parse(hostname, HOSTNAME);
  },
  // https://url.spec.whatwg.org/#dom-url-port
  getPort: function () {
    var port = this.port;
    return port === null ? '' : $toString(port);
  },
  setPort: function (port) {
    if (this.cannotHaveUsernamePasswordPort()) return;
    port = $toString(port);
    if (port === '') this.port = null;
    else this.parse(port, PORT);
  },
  // https://url.spec.whatwg.org/#dom-url-pathname
  getPathname: function () {
    var path = this.path;
    return this.cannotBeABaseURL ? path[0] : path.length ? '/' + join(path, '/') : '';
  },
  setPathname: function (pathname) {
    if (this.cannotBeABaseURL) return;
    this.path = [];
    this.parse(pathname, PATH_START);
  },
  // https://url.spec.whatwg.org/#dom-url-search
  getSearch: function () {
    var query = this.query;
    return query ? '?' + query : '';
  },
  setSearch: function (search) {
    search = $toString(search);
    if (search === '') {
      this.query = null;
    } else {
      if (charAt(search, 0) === '?') search = stringSlice(search, 1);
      this.query = '';
      this.parse(search, QUERY);
    }
    this.searchParams.update();
  },
  // https://url.spec.whatwg.org/#dom-url-searchparams
  getSearchParams: function () {
    return this.searchParams.getFacade();
  },
  // https://url.spec.whatwg.org/#dom-url-hash
  getHash: function () {
    var fragment = this.fragment;
    return fragment ? '#' + fragment : '';
  },
  setHash: function (hash) {
    hash = $toString(hash);
    if (hash === '') {
      this.fragment = null;
      return;
    }
    if (charAt(hash, 0) === '#') hash = stringSlice(hash, 1);
    this.fragment = '';
    this.parse(hash, FRAGMENT);
  },
  update: function () {
    this.query = this.searchParams.serialize() || null;
    this.sync();
    if (!DESCRIPTORS) {
      this.facade.href = this.serialize();
      this.facade.search = this.getSearch();
    }
  },
  // writes the state to the native object of the instance
  sync: function () {
    if (nativeSetHref) try {
      nativeSetHref(this.facade, this.serialize());
    } catch (error) {
      nativeSetHref(this.facade, NATIVE_FALLBACK);
    }
  }
};

// `URL` constructor
// https://url.spec.whatwg.org/#url-class
var URLConstructor = function URL(url /* , base */) {
  var that = anInstance(this, URLPrototype);
  var base = validateArgumentsLength(arguments.length, 1) > 1 ? arguments[1] : undefined;
  var state = new URLState(url, false, base);
  // the prototype of the created object is kept for subclasses
  if (nativeSetHref) that = setPrototypeOf(new NativeURL(NATIVE_FALLBACK), getPrototypeOf(that));
  setInternalState(that, state);
  state.sync();
  if (!DESCRIPTORS) {
    that.href = state.serialize();
    that.origin = state.getOrigin();
    that.protocol = state.getProtocol();
    that.username = state.getUsername();
    that.password = state.getPassword();
    that.host = state.getHost();
    that.hostname = state.getHostname();
    that.port = state.getPort();
    that.pathname = state.getPathname();
    that.search = state.getSearch();
    that.searchParams = state.getSearchParams();
    that.hash = state.getHash();
  }
  return that;
};

var URLPrototype = URLConstructor.prototype;

if (nativeSetHref) setPrototypeOf(URLPrototype, NativeURLPrototype);

var accessorDescriptor = function (getter, setter) {
  return {
    get: function () {
      return getInternalURLState(this)[getter]();
    },
    set: setter && function (value) {
      var state = getInternalURLState(this);
      state[setter]($toString(value));
      state.sync();
    },
    configurable: true,
    enumerable: true
  };
};

if (DESCRIPTORS) {
  // `URL.prototype.href` accessors pair
  // https://url.spec.whatwg.org/#dom-url-href
  defineBuiltInAccessor(URLPrototype, 'href', accessorDescriptor('serialize', 'setHref'));
  // `URL.prototype.origin` getter
  // https://url.spec.whatwg.org/#dom-url-origin
  defineBuiltInAccessor(URLPrototype, 'origin', accessorDescriptor('getOrigin'));
  // `URL.prototype.protocol` accessors pair
  // https://url.spec.whatwg.org/#dom-url-protocol
  defineBuiltInAccessor(URLPrototype, 'protocol', accessorDescriptor('getProtocol', 'setProtocol'));
  // `URL.prototype.username` accessors pair
  // https://url.spec.whatwg.org/#dom-url-username
  defineBuiltInAccessor(URLPrototype, 'username', accessorDescriptor('getUsername', 'setUsername'));
  // `URL.prototype.password` accessors pair
  // https://url.spec.whatwg.org/#dom-url-password
  defineBuiltInAccessor(URLPrototype, 'password', accessorDescriptor('getPassword', 'setPassword'));
  // `URL.prototype.host` accessors pair
  // https://url.spec.whatwg.org/#dom-url-host
  defineBuiltInAccessor(URLPrototype, 'host', accessorDescriptor('getHost', 'setHost'));
  // `URL.prototype.hostname` accessors pair
  // https://url.spec.whatwg.org/#dom-url-hostname
  defineBuiltInAccessor(URLPrototype, 'hostname', accessorDescriptor('getHostname', 'setHostname'));
  // `URL.prototype.port` accessors pair
  // https://url.spec.whatwg.org/#dom-url-port
  defineBuiltInAccessor(URLPrototype, 'port', accessorDescriptor('getPort', 'setPort'));
  // `URL.prototype.pathname` accessors pair
  // https://url.spec.whatwg.org/#dom-url-pathname
  defineBuiltInAccessor(URLPrototype, 'pathname', accessorDescriptor('getPathname', 'setPathname'));
  // `URL.prototype.search` accessors pair
  // https://url.spec.whatwg.org/#dom-url-search
  defineBuiltInAccessor(URLPrototype, 'search', accessorDescriptor('getSearch', 'setSearch'));
  // `URL.prototype.searchParams` getter
  // https://url.spec.whatwg.org/#dom-url-searchparams
  defineBuiltInAccessor(URLPrototype, 'searchParams', accessorDescriptor('getSearchParams'));
  // `URL.prototype.hash` accessors pair
  // https://url.spec.whatwg.org/#dom-url-hash
  defineBuiltInAccessor(URLPrototype, 'hash', accessorDescriptor('getHash', 'setHash'));
}

// `URL.prototype.toJSON` method
// https://url.spec.whatwg.org/#dom-url-tojson
defineBuiltIn(URLPrototype, 'toJSON', function toJSON() {
  return getInternalURLState(this).serialize();
}, { enumerable: true });

// `URL.prototype.toString` method
// https://url.spec.whatwg.org/#URL-stringification-behavior
defineBuiltIn(URLPrototype, 'toString', function toString() {
  return getInternalURLState(this).serialize();
}, { enumerable: true });

if (NativeURL) {
  var nativeCreateObjectURL = NativeURL.createObjectURL;
  var nativeRevokeObjectURL = NativeURL.revokeObjectURL;
  // `URL.createObjectURL` method
  // https://developer.mozilla.org/en-US/docs/Web/API/URL/createObjectURL_static
  if (nativeCreateObjectURL) defineBuiltIn(URLConstructor, 'createObjectURL', bind(nativeCreateObjectURL, NativeURL), { enumerable: true });
  // `URL.revokeObjectURL` method
  // https://developer.mozilla.org/en-US/docs/Web/API/URL/revokeObjectURL_static
  if (nativeRevokeObjectURL) defineBuiltIn(URLConstructor, 'revokeObjectURL', bind(nativeRevokeObjectURL, NativeURL), { enumerable: true });
}

setToStringTag(URLConstructor, 'URL');

// The pure version needs its own constructor when replacing static methods like `parse`.
$({ global: true, constructor: true, wrap: true, arity: 1, forced: !USE_NATIVE_URL, sham: !DESCRIPTORS }, {
  URL: URLConstructor
});


/***/ }),
/* 97 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var getBuiltIn = __webpack_require__(23);
var fails = __webpack_require__(6);
var wellKnownSymbol = __webpack_require__(38);
var DESCRIPTORS = __webpack_require__(5);
var ENVIRONMENT = __webpack_require__(32);
var IS_PURE = __webpack_require__(27);

var denoVersion = getBuiltIn('Deno', 'version');
var ITERATOR = wellKnownSymbol('iterator');

// an invalid URL that the native constructor does not reject
var accepts = function (input) {
  try {
    // eslint-disable-next-line no-restricted-globals -- required for testing
    return !!new URL(input);
  } catch (error) { /* empty */ }
};

module.exports = !fails(function () {
  /* eslint-disable no-restricted-globals -- required for testing */
  // Deno 1.25-1.43 drops the `__proto__` record key once the accessor is installed,
  // even if polyfill is loaded after this check
  if (denoVersion && /^1\.(?:2[5-9]|3\d|4[0-3])\./.test(denoVersion.deno)) return true;
  // eslint-disable-next-line unicorn/relative-url-style -- required for testing
  var url = new URL('b?a=1&b=2&c=3', 'https://a');
  var params = url.searchParams;
  var params2 = new URLSearchParams('a=1&a=2&b=3');
  var result = '';
  url.pathname = 'c%20d';
  params.forEach(function (value, key) {
    params['delete']('b');
    result += key + value;
  });
  params2['delete']('a', 2);
  // `undefined` case is a Chromium 117 bug
  // https://issues.chromium.org/issues/40278437
  params2['delete']('b', undefined);
  return (IS_PURE && (!url.toJSON || !params2.has('a', 1) || params2.has('a', 2) || !params2.has('a', undefined) || params2.has('b')))
    || (!params.size && (IS_PURE || !DESCRIPTORS))
    || !params.sort
    || url.href !== 'https://a/c%20d?a=1&c=3'
    || params.get('c') !== '3'
    || String(new URLSearchParams('?a=1')) !== 'a=1'
    || !params[ITERATOR]
    // throws in Edge
    || new URL('https://a@b').username !== 'a'
    || new URLSearchParams(new URLSearchParams('a=b')).get('a') !== 'b'
    // not punycoded in Edge
    || new URL('https://\u0442\u0435\u0441\u0442').host !== 'xn--e1aybc'
    // not escaped in Chrome 62-
    || new URL('https://a#\u0431').hash !== '#%D0%B1'
    // fails in Chrome 66-
    || result !== 'a1c3'
    // throws in Safari 14.0-: https://bugs.webkit.org/show_bug.cgi?id=215734
    || new URL('https://x', undefined).host !== 'x'
    // forbidden host code points are accepted in Safari 15.3-, NodeJS 18.5- and Deno 1.25.1-
    || accepts('http://a\u0001b')
    // hosts ending in an invalid number are accepted there, in Chrome 94- and Firefox 118-
    || accepts('http://foo.09')
    // non-special URLs have no host in Chrome 129- and Firefox 132-
    // eslint-disable-next-line unicorn/relative-url-style -- required for testing
    || new URL('i', 'sc://ho/pa').host !== 'ho'
    // and accept forbidden host code points there
    || accepts('sc://a<b')
    // hosts that are IPv4 addresses only after percent-decoding break URLs
    // in NodeJS 18.17 - 18.19, 20.0 - 20.11 and 21.0 - 21.6
    || new URL('http://127.0.0.%31').host !== '127.0.0.1'
    // Bun 0.2.0-1.0.3 gets the origin of blob URLs wrong. Earlier Bun cannot safely replace both constructors.
    // https://github.com/oven-sh/bun/pull/5825
    || (ENVIRONMENT === 'BUN' && new URL('blob:https://a/b').origin !== 'https://a')
    // record keys that shadow `Object.prototype` are dropped in NodeJS 16.17 - 18.16 and 19
    || String(new URLSearchParams({ constructor: 1 })) !== 'constructor=1';
  /* eslint-enable no-restricted-globals -- required for testing */
});


/***/ }),
/* 98 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var uncurryThis = __webpack_require__(99);
var aCallable = __webpack_require__(35);
var NATIVE_BIND = __webpack_require__(8);

var bind = uncurryThis(uncurryThis.bind);

// optional / simple context binding
module.exports = function (fn, that) {
  aCallable(fn);
  return that === undefined ? fn : NATIVE_BIND ? bind(fn, that) : function (/* ...args */) {
    return fn.apply(that, arguments);
  };
};


/***/ }),
/* 99 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var classofRaw = __webpack_require__(19);
var uncurryThis = __webpack_require__(18);

module.exports = function (fn) {
  // Nashorn bug:
  //   https://github.com/zloirock/core-js/issues/1128
  //   https://github.com/zloirock/core-js/issues/1130
  if (classofRaw(fn) === 'Function') return uncurryThis(fn);
};


/***/ }),
/* 100 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var V8_NAMES_ORDER_BUG = __webpack_require__(57);
var IE_NULL_PROTOTYPE_BUG = __webpack_require__(101);
var uncurryThis = __webpack_require__(18);
var fails = __webpack_require__(6);
var objectEnumerationBug = __webpack_require__(102);
var objectKeys = __webpack_require__(80);
var objectGetPrototypeOf = __webpack_require__(82);
var ownKeys = __webpack_require__(56);
var getOwnPropertyDescriptorModule = __webpack_require__(4);
var getOwnPropertySymbolsModule = __webpack_require__(68);
var toObject = __webpack_require__(12);
var IndexedObject = __webpack_require__(17);

// eslint-disable-next-line es/no-object-assign -- safe
var $assign = Object.assign;
var concat = uncurryThis([].concat);

// `Object.assign` method
// https://tc39.es/ecma262/#sec-object.assign
module.exports = objectEnumerationBug('assign') || fails(function () {
  // should work with symbols and should have deterministic property order (V8 bug)
  var A = {};
  var B = {};
  // eslint-disable-next-line es/no-symbol -- safe
  var symbol = Symbol('assign detection');
  var alphabet = 'abcdefghijklmnopqrst';
  A[symbol] = 7;
  // eslint-disable-next-line es/no-array-prototype-foreach -- safe
  alphabet.split('').forEach(function (chr) { B[chr] = chr; });
  return $assign({}, A)[symbol] !== 7 || objectKeys($assign({}, B)).join('') !== alphabet;
}) ? function assign(target, source) { // eslint-disable-line no-unused-vars -- required for `.length`
  var T = toObject(target);
  var argumentsLength = arguments.length;
  var index = 1;
  var getOwnPropertySymbols = getOwnPropertySymbolsModule.f;
  var getOwnPropertyDescriptor = getOwnPropertyDescriptorModule.f;
  while (argumentsLength > index) {
    var S = IndexedObject(arguments[index++]);
    var IE_WORKAROUND = IE_NULL_PROTOTYPE_BUG && objectGetPrototypeOf(S) === null;
    var keys = DESCRIPTORS && !V8_NAMES_ORDER_BUG ? ownKeys(S) : objectKeys(S);
    if ((!DESCRIPTORS || V8_NAMES_ORDER_BUG) && getOwnPropertySymbols) keys = concat(keys, getOwnPropertySymbols(S));
    var length = keys.length;
    var j = 0;
    var key, descriptor;
    while (length > j) {
      key = keys[j++];
      descriptor = DESCRIPTORS && getOwnPropertyDescriptor(S, key);
      if (!DESCRIPTORS || (descriptor ? descriptor.enumerable : IE_WORKAROUND && key in S)) T[key] = S[key];
    }
  } return T;
} : $assign;


/***/ }),
/* 101 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var fails = __webpack_require__(6);

// TODO: remove in core-js@4
// IE10 cannot get descriptors of integer keys on some null-prototype objects.
module.exports = DESCRIPTORS && fails(function () {
  // eslint-disable-next-line es/no-object-create -- required for testing
  var object = Object.create(null);
  object[2] = 2;
  // eslint-disable-next-line es/no-object-getownpropertydescriptor -- required for testing
  return !Object.getOwnPropertyDescriptor(object, 2);
});


/***/ }),
/* 102 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var fails = __webpack_require__(6);

// eslint-disable-next-line es/no-object-defineproperty -- required for testing
var defineProperty = Object.defineProperty;

// Rhino skips keys that become enumerable, and Edge can copy keys that become non-enumerable.
module.exports = function (METHOD_NAME) {
  var method = Object[METHOD_NAME];
  return !method || DESCRIPTORS && fails(function () {
    var read = '';
    var source = { a: 1, b: 2, c: 3 };
    defineProperty(source, 'b', { enumerable: false });
    defineProperty(source, 'a', { get: function () {
      defineProperty(source, 'b', { enumerable: true, get: function () { read += 'b'; } });
      defineProperty(source, 'c', { enumerable: false, get: function () { read += 'c'; } });
    } });
    if (METHOD_NAME === 'assign') method({}, source);
    else method(source);
    return read !== 'b';
  });
};


/***/ }),
/* 103 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var createPropertyDescriptor = __webpack_require__(10);

var $Array = Array;
// eslint-disable-next-line es/no-object-defineproperty -- guarded by DESCRIPTORS
var defineProperty = Object.defineProperty;

// Dense internal lists with normalized bounds. Avoid Array species and inherited index setters.
module.exports = function (list, start, end) {
  var k = start || 0;
  var fin = end === undefined ? list.length : end;
  var result = new $Array(fin > k ? fin - k : 0);
  for (var n = 0; k < fin; k++, n++) {
    var value = list[k];
    if (DESCRIPTORS && n in result) defineProperty(result, n, createPropertyDescriptor(0, value));
    else result[n] = value;
  }
  return result;
};


/***/ }),
/* 104 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var uncurryThis = __webpack_require__(18);
var toIntegerOrInfinity = __webpack_require__(63);
var toString = __webpack_require__(70);
var requireObjectCoercible = __webpack_require__(15);

var charAt = uncurryThis(''.charAt);
var charCodeAt = uncurryThis(''.charCodeAt);
var stringSlice = uncurryThis(''.slice);

var createMethod = function (CONVERT_TO_STRING) {
  return function ($this, pos) {
    var S = toString(requireObjectCoercible($this));
    var position = toIntegerOrInfinity(pos);
    var size = S.length;
    var first, second;
    if (position < 0 || position >= size) return CONVERT_TO_STRING ? '' : undefined;
    first = charCodeAt(S, position);
    return first < 0xD800 || first > 0xDBFF || position + 1 === size
      || (second = charCodeAt(S, position + 1)) < 0xDC00 || second > 0xDFFF
        ? CONVERT_TO_STRING
          ? charAt(S, position)
          : first
        : CONVERT_TO_STRING
          ? stringSlice(S, position, position + 2)
          : (first - 0xD800 << 10) + (second - 0xDC00) + 0x10000;
  };
};

module.exports = {
  // `String.prototype.codePointAt` method
  // https://tc39.es/ecma262/#sec-string.prototype.codepointat
  codeAt: createMethod(false),
  // `String.prototype.at` method
  // https://github.com/mathiasbynens/String.prototype.at
  charAt: createMethod(true)
};


/***/ }),
/* 105 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var uncurryThis = __webpack_require__(99);
var punycode = __webpack_require__(106);
var data = __webpack_require__(117);

var fromCharCode = String.fromCharCode;
var fromCodePoint = punycode.ucs2encode;
var toCodePoints = punycode.ucs2decode;
// captured on load, checked by behavior on the first use
// eslint-disable-next-line es/no-string-prototype-normalize -- safe
var normalize = uncurryThis(''.normalize);
var charAt = uncurryThis(''.charAt);
var charCodeAt = uncurryThis(''.charCodeAt);
var exec = uncurryThis(/./.exec);
var join = uncurryThis([].join);
var push = uncurryThis([].push);
var split = uncurryThis(''.split);
var stringIndexOf = uncurryThis(''.indexOf);
var stringSlice = uncurryThis(''.slice);
var toLowerCase = uncurryThis(''.toLowerCase);

// eslint-disable-next-line regexp/no-control-character -- safe
var NON_ASCII = /[^\u0000-\u007F]/;
var SEPARATORS = /[.\u3002\uFF0E\uFF61]/;
// Mathematical Latin letters encoded in Letterlike Symbols, with their UTS#46 mappings.
var MATH_LATIN_CHARACTERS = '\u2102\u2107\u210A\u210B\u210C\u210D\u210E\u210F\u2110\u2111\u2112\u2113\u2115'
  + '\u2119\u211A\u211B\u211C\u211D\u2124\u2128\u212C\u212D\u212F\u2130\u2131'
  + '\u2133\u2134\u2139\u2145\u2146\u2147\u2148\u2149';
var MATH_LATIN_MAPPING = 'c\u025Bghhhh\u0127iillnpqrrrzzbceefmoiddeij';
var CYRILLIC_MAPPING = '\u0432\u0434\u043E\u0441\u0442\u0442\u044A\u0463\uA64B';
// Supplementary capitals that older engines do not lowercase: the first one, the last one, the distance.
var SUPPLEMENTARY_CAPITALS = [
  [0x10400, 0x10427, 0x28], // Deseret
  [0x104B0, 0x104D3, 0x28], // Osage
  [0x10C80, 0x10CB2, 0x40], // Old Hungarian
  [0x118A0, 0x118BF, 0x20], // Warang Citi
  [0x1E900, 0x1E921, 0x22] // Adlam
];
// Bidi classes: R holds R and AL, NEUTRAL holds ES, CS, ET, ON and BN
var L = 0;
var R = 1;
var AN = 2;
var EN = 3;
var NSM = 4;
var NEUTRAL = 5;

var tables = {};
// tables of normalization-sensitive code points newer than the native normalization
var untrusted = [];
var NFC_SUPPORT = false;
var NFKC_SUPPORT = false;
var initialized = false;

// the format is described in the data module
var unpack = function (packed) {
  var result = [];
  var value = 0;
  var code = 0;
  var index = 0;
  var digit;
  for (; index < packed.length; index++) {
    digit = charCodeAt(packed, index);
    if (digit > 96) value = value * 26 + digit - 97;
    else {
      push(result, code += value * 26 + digit - 65);
      value = 0;
    }
  }
  return result;
};

var inTable = function (table, code) {
  var low = 0;
  var high = table.length;
  var middle;
  while (low < high) {
    middle = low + high >> 1;
    if (table[middle] > code) high = middle;
    else low = middle + 1;
  }
  return low % 2 === 1;
};

var has = function (name, code) {
  return inTable(tables[name] || (tables[name] = unpack(data[name])), code);
};

var initialize = function () {
  var index = 0;
  initialized = true;
  // a stub returns its argument, so the forms are checked separately and by the result
  if (!normalize) return;
  NFC_SUPPORT = normalize('A\u030A', 'NFC') === '\u00C5';
  NFKC_SUPPORT = normalize('\uFB03', 'NFKC') === 'ffi';
  if (NFC_SUPPORT) for (; index < data.sentinels.length; index++) {
    // a combining mark known to the normalization is reordered with the marks around it
    if (charAt(normalize('\u0301' + data.sentinels[index] + '\u0316', 'NFC'), 0) === '\u0301') {
      push(untrusted, unpack(data.sensitive[index]));
    }
  }
};

// IDNA status valid or deviation, https://www.unicode.org/reports/tr46/#IDNA_Mapping_Table
var isValid = function (code) {
  return code < 0x80 ? code < 0x41 || code > 0x5A : has('valid', code);
};

var isIgnored = function (code) {
  return code === 0xAD || code === 0x34F || code === 0x200B || code === 0x3164
    || code === 0xFEFF || code === 0xFFA0
    || (code >= 0x115F && code <= 0x1160)
    || (code >= 0x17B4 && code <= 0x17B5)
    || (code >= 0x180B && code <= 0x180F)
    || (code >= 0x2060 && code <= 0x2064) || (code >= 0x206A && code <= 0x206F)
    || (code >= 0xFE00 && code <= 0xFE0F)
    || (code >= 0x1BCA0 && code <= 0x1BCA3)
    || (code >= 0x1D173 && code <= 0x1D17A)
    || (code >= 0xE0100 && code <= 0xE01EF);
};

// Unassigned positions of the mathematical Latin alphabets, which the mapping below would turn into letters.
var isUnassignedMathematical = function (code) {
  switch (code) {
    case 0x1D455: case 0x1D49D: case 0x1D4A0: case 0x1D4A1:
    case 0x1D4A3: case 0x1D4A4: case 0x1D4A7: case 0x1D4A8:
    case 0x1D4AD: case 0x1D4BA: case 0x1D4BC: case 0x1D4C4:
    case 0x1D506: case 0x1D50B: case 0x1D50C: case 0x1D515:
    case 0x1D51D: case 0x1D53A: case 0x1D53F: case 0x1D545:
    case 0x1D547: case 0x1D548: case 0x1D549: case 0x1D551:
      return true;
  } return false;
};

// The mapping of a code point that is neither valid nor ignored. It covers what the native normalization
// and case mapping miss or do not know yet; a result that is still not valid is rejected by the validation.
var mapCodePoint = function (code, character) {
  var index, range;
  // Mathematical Latin alphabets repeat A-Z / a-z.
  if (code >= 0x1D400 && code <= 0x1D6A3) return fromCharCode(0x61 + (code - 0x1D400) % 26);
  // Mathematical bold, double-struck, sans-serif, sans-serif bold, and monospace digits.
  if (code >= 0x1D7CE && code <= 0x1D7FF) return fromCharCode(0x30 + (code - 0x1D7CE) % 10);
  // Additional mathematical Latin letters, including the missing alphabet positions.
  if (code >= 0x2102 && code <= 0x2149) {
    index = stringIndexOf(MATH_LATIN_CHARACTERS, character);
    if (index !== -1) return charAt(MATH_LATIN_MAPPING, index);
  }
  // full-width forms
  if (code >= 0xFF01 && code <= 0xFF5E) return toLowerCase(fromCharCode(code - 0xFEE0));
  // Cherokee case folding uses capitals, unlike lowercasing
  if (code >= 0x13F8 && code <= 0x13FD) return fromCharCode(code - 8);
  if (code >= 0xAB70 && code <= 0xABBF) return fromCharCode(code - 0x97D0);
  // Georgian capitals, which some engines lowercase to Mkhedruli instead of Nuskhuri
  if (code >= 0x10A0 && code <= 0x10CD) return fromCharCode(code + 0x1C60);
  // historic Cyrillic letters
  if (code >= 0x1C80 && code <= 0x1C88) return charAt(CYRILLIC_MAPPING, code - 0x1C80);
  // Greek ypogegrammeni / prosgegrammeni expands to a separate iota
  if (code >= 0x1F80 && code <= 0x1FAF) {
    return fromCharCode((code & 7) + (code < 0x1F90 ? 0x1F00 : code < 0x1FA0 ? 0x1F20 : 0x1F60)) + '\u03B9';
  }
  if (code > 0xFFFF) for (index = 0; index < SUPPLEMENTARY_CAPITALS.length; index++) {
    range = SUPPLEMENTARY_CAPITALS[index];
    if (code >= range[0] && code <= range[1]) return fromCodePoint(code + range[2]);
  }
  switch (code) {
    // Mathematical italic dotless i / j and the Unicode 18 long s ligature.
    case 0x1D6A4: return '\u0131';
    case 0x1D6A5: return '\u0237';
    case 0x1D6A6: return 'ss';
    case 0x345: return '\u03B9';
    // some engines lowercase these two capitals to other letters
    case 0x130: return 'i\u0307';
    case 0x18E: return '\u01DD';
    // old V8 lowercases even an isolated capital sigma to final sigma
    case 0x3A3: return '\u03C3';
    case 0x1FB2: return '\u1F70\u03B9';
    case 0x1FB3: case 0x1FBC: return '\u03B1\u03B9';
    case 0x1FB4: return '\u03AC\u03B9';
    case 0x1FB7: return '\u1FB6\u03B9';
    case 0x1FC2: return '\u1F74\u03B9';
    case 0x1FC3: case 0x1FCC: return '\u03B7\u03B9';
    case 0x1FC4: return '\u03AE\u03B9';
    case 0x1FC7: return '\u1FC6\u03B9';
    case 0x1FF2: return '\u1F7C\u03B9';
    case 0x1FF3: case 0x1FFC: return '\u03C9\u03B9';
    case 0x1FF4: return '\u03CE\u03B9';
    case 0x1FF7: return '\u1FF6\u03B9';
  }
  // Lowercase each code point independently, without the Final_Sigma context.
  return toLowerCase(character);
};

// https://www.unicode.org/reports/tr46/#ProcessingStepMap
// `null` for a code point that must not be mapped: an unassigned position of the mathematical alphabets
// or a compatibility character that brings a label separator
var mapDomain = function (domain) {
  var codePoints = toCodePoints(domain);
  var result = '';
  var index = 0;
  var code, character, compatible, pieces, pieceIndex, piece;
  for (; index < codePoints.length; index++) {
    code = codePoints[index];
    character = fromCodePoint(code);
    if (code < 0x80) result += toLowerCase(character);
    // valid code points and deviations stay as they are, whatever the engine knows about them
    else if (has('valid', code)) result += character;
    else if (isIgnored(code)) continue;
    else if (code === 0x3002 || code === 0xFF0E || code === 0xFF61) result += '.';
    else if (isUnassignedMathematical(code)) return null;
    else {
      // old JavaScriptCore returns a Latin-1 string as it is, so such a code point is normalized with a wider one
      compatible = !NFKC_SUPPORT ? character
        : code < 0x100 ? stringSlice(normalize(character + '\u4E00', 'NFKC'), 0, -1)
        : normalize(character, 'NFKC');
      if (compatible === character) result += mapCodePoint(code, character);
      else {
        if (exec(SEPARATORS, compatible)) return null;
        pieces = toCodePoints(compatible);
        for (pieceIndex = 0; pieceIndex < pieces.length; pieceIndex++) {
          piece = pieces[pieceIndex];
          // a final sigma that is not in the input is a compatibility variant of sigma
          result += piece === 0x3C2 ? '\u03C3' : isValid(piece) ? fromCodePoint(piece) : mapCodePoint(piece, fromCodePoint(piece));
        }
      }
    }
  }
  return result;
};

var isTransparent = function (code) {
  return has('bidiNSM', code) || has('transparent', code);
};

// https://www.rfc-editor.org/rfc/rfc5892.html#appendix-A.1
// https://www.rfc-editor.org/rfc/rfc5892.html#appendix-A.2
var checkJoiners = function (codePoints) {
  var length = codePoints.length;
  var index = 0;
  var code, cursor;
  for (; index < length; index++) {
    code = codePoints[index];
    if (code !== 0x200C && code !== 0x200D) continue;
    if (index && has('virama', codePoints[index - 1])) continue;
    if (code === 0x200D) return false;
    for (cursor = index - 1; cursor >= 0 && isTransparent(codePoints[cursor]);) cursor--;
    if (cursor < 0 || !(has('joiningL', codePoints[cursor]) || has('joiningD', codePoints[cursor]))) return false;
    for (cursor = index + 1; cursor < length && isTransparent(codePoints[cursor]);) cursor++;
    if (cursor === length || !(has('joiningR', codePoints[cursor]) || has('joiningD', codePoints[cursor]))) return false;
  }
  return true;
};

// https://www.unicode.org/reports/tr46/#Validity_Criteria
// with the URL Standard parameters, without the Bidi rule, which needs the whole domain
var isValidLabel = function (codePoints) {
  var length = codePoints.length;
  var index = 0;
  var code, guard;
  for (; index < length; index++) {
    code = codePoints[index];
    if (!isValid(code)) return false;
    for (guard = 0; guard < untrusted.length; guard++) {
      if (inTable(untrusted[guard], code)) return false;
    }
  }
  code = codePoints[0];
  // General_Category=Mark
  return !(code > 0x2FF && (has('bidiNSM', code) || has('mark', code))) && checkJoiners(codePoints);
};

var bidiClass = function (code) {
  if (code < 0x80) return code > 0x60 && code < 0x7B ? L : code > 0x2F && code < 0x3A ? EN : NEUTRAL;
  return has('bidiR', code) ? R
    : has('bidiAN', code) ? AN
    : has('bidiEN', code) ? EN
    : has('bidiNSM', code) ? NSM
    : has('bidiNeutral', code) ? NEUTRAL
    : L;
};

// https://www.rfc-editor.org/rfc/rfc5893.html#section-2
var checkBidi = function (codePoints) {
  var first = bidiClass(codePoints[0]);
  var rtl = first === R;
  var last = first;
  var hasEN = false;
  var hasAN = false;
  var index = 0;
  var type;
  if (!rtl && first !== L) return false;
  for (; index < codePoints.length; index++) {
    type = bidiClass(codePoints[index]);
    if (type === NSM) continue;
    if (type === EN) hasEN = true;
    else if (type === AN) hasAN = true;
    if (rtl ? type === L : type === R || type === AN) return false;
    last = type;
  }
  return rtl ? (last === R || last === EN || last === AN) && !(hasEN && hasAN) : last === L || last === EN;
};

// https://url.spec.whatwg.org/#concept-domain-to-ascii
// UTS#46 processing with the URL Standard parameters over the native normalization and case mapping.
// The mapping and normalization tables are too large to ship, so what the engine does not provide
// is rejected rather than converted to another host. Code points, marks, joiners and the Bidi rule
// are validated against Unicode tables shipped with the polyfill.
// Not covered:
// - in engines without `String.prototype.normalize`, domains are not normalized and compatibility
//   characters outside the mapping above are rejected;
// - code points newer than the Unicode version of the engine are rejected if they are
//   normalization-sensitive or need a mapping outside the mapping above.
module.exports = function (domain) {
  var labels, validated, index, label, codePoints, bidi, cursor, code, encoded;
  // an ASCII domain only needs lowercasing, whatever its Punycode labels hold
  if (!exec(NON_ASCII, domain)) return domain === '' ? null : toLowerCase(domain);
  if (!initialized) initialize();
  domain = mapDomain(domain);
  if (domain === null) return null;
  if (NFC_SUPPORT) domain = normalize(domain, 'NFC');
  labels = split(domain, '.');
  validated = [];
  bidi = false;
  for (index = 0; index < labels.length; index++) {
    label = labels[index];
    if (stringSlice(label, 0, 4) === 'xn--') {
      if (exec(NON_ASCII, label)) return null;
      label = punycode.decode(stringSlice(label, 4));
      if (label === null || !exec(NON_ASCII, label) || stringSlice(label, 0, 4) === 'xn--') return null;
      if (NFC_SUPPORT && normalize(label, 'NFC') !== label) return null;
    }
    codePoints = toCodePoints(label);
    if (!isValidLabel(codePoints)) return null;
    for (cursor = 0; !bidi && cursor < codePoints.length; cursor++) {
      code = codePoints[cursor];
      // the first right-to-left code point is U+0590
      bidi = code > 0x58F && (has('bidiR', code) || has('bidiAN', code));
    }
    if (exec(NON_ASCII, label)) {
      encoded = punycode.encode(label);
      if (encoded === null) return null;
      label = 'xn--' + encoded;
    }
    labels[index] = label;
    push(validated, codePoints);
  }
  // a domain with a right-to-left label is a Bidi domain name, its every label follows the Bidi rule
  if (bidi) for (index = 0; index < validated.length; index++) {
    if (validated[index].length && !checkBidi(validated[index])) return null;
  }
  domain = join(labels, '.');
  return domain === '' ? null : domain;
};


/***/ }),
/* 106 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// based on https://github.com/mathiasbynens/punycode.js/blob/main/punycode.js
// TODO: in core-js@4, replace the direct /modules/ require with an implicit dependency
__webpack_require__(107);
var uncurryThis = __webpack_require__(18);
var getBuiltInPrototypeMethod = __webpack_require__(116);

var arraySort = uncurryThis(getBuiltInPrototypeMethod('Array', 'sort'));

var maxInt = 2147483647; // aka. 0x7FFFFFFF or 2^31-1
var base = 36;
var tMin = 1;
var tMax = 26;
var skew = 38;
var damp = 700;
var initialBias = 72;
var initialN = 128; // 0x80
var delimiter = '-'; // '\x2D'
var baseMinusTMin = base - tMin;

var floor = Math.floor;
var fromCharCode = String.fromCharCode;
var charCodeAt = uncurryThis(''.charCodeAt);
var join = uncurryThis([].join);
var lastIndexOf = uncurryThis(''.lastIndexOf);
var push = uncurryThis([].push);

/**
 * Creates an array containing the numeric code points of each Unicode
 * character in the string. While JavaScript uses UCS-2 internally,
 * this function will convert a pair of surrogate halves (each of which
 * UCS-2 exposes as separate characters) into a single code point,
 * matching UTF-16.
 */
var ucs2decode = function (string) {
  var output = [];
  var counter = 0;
  var length = string.length;
  while (counter < length) {
    var value = charCodeAt(string, counter++);
    if (value >= 0xD800 && value <= 0xDBFF && counter < length) {
      // It's a high surrogate, and there is a next character.
      var extra = charCodeAt(string, counter++);
      if ((extra & 0xFC00) === 0xDC00) { // Low surrogate.
        push(output, ((value & 0x3FF) << 10) + (extra & 0x3FF) + 0x10000);
      } else {
        // It's an unmatched surrogate; only append this code unit, in case the
        // next code unit is the high surrogate of a surrogate pair.
        push(output, value);
        counter--;
      }
    } else {
      push(output, value);
    }
  }
  return output;
};

/**
 * Creates a string of a Unicode code point, a pair of surrogate halves
 * for a code point of a supplementary plane.
 */
var ucs2encode = function (codePoint) {
  return codePoint < 0x10000
    ? fromCharCode(codePoint)
    : fromCharCode(0xD7C0 + (codePoint >> 10), 0xDC00 + (codePoint & 0x3FF));
};

/**
 * Converts a digit/integer into a basic code point.
 */
var digitToBasic = function (digit) {
  //  0..25 map to ASCII a..z
  // 26..35 map to ASCII 0..9
  return digit + 22 + 75 * (digit < 26);
};

/**
 * Bias adaptation function as per section 3.4 of RFC 3492.
 * https://datatracker.ietf.org/doc/html/rfc3492#section-3.4
 */
var adapt = function (delta, numPoints, firstTime) {
  var k = 0;
  delta = firstTime ? floor(delta / damp) : delta >> 1;
  delta += floor(delta / numPoints);
  while (delta > baseMinusTMin * tMax >> 1) {
    delta = floor(delta / baseMinusTMin);
    k += base;
  }
  return floor(k + (baseMinusTMin + 1) * delta / (delta + skew));
};

// Represent delta as a generalized variable-length integer.
var encodeDelta = function (delta, bias, output) {
  var k = base;
  while (true) {
    var t = k <= bias ? tMin : k >= bias + tMax ? tMax : k - bias;
    if (delta < t) break;
    var deltaMinusT = delta - t;
    var baseMinusT = base - t;
    push(output, fromCharCode(digitToBasic(t + deltaMinusT % baseMinusT)));
    delta = floor(deltaMinusT / baseMinusT);
    k += base;
  }
  push(output, fromCharCode(digitToBasic(delta)));
};

// Build a Fenwick tree of handled positions in linear time.
var buildTree = function (tree) {
  var length = tree.length;
  for (var i = 1; i < length; i++) {
    var j = i + (i & -i);
    if (j < length) tree[j] += tree[i];
  }
};

var countBefore = function (tree, index) {
  var count = 0;
  for (; index > 0; index -= index & -index) count += tree[index];
  return count;
};

var addPosition = function (tree, index) {
  for (index++; index < tree.length; index += index & -index) tree[index]++;
};

/**
 * Converts a string of Unicode symbols (e.g. a domain name label) to a
 * Punycode string of ASCII-only symbols.
 * Returns `null` on overflow.
 */
var encode = function (input) {
  var output = [];
  var order = [];
  var tree = [0];

  // Convert the input in UCS-2 to an array of Unicode code points.
  input = ucs2decode(input);

  // Initialize the state.
  var n = initialN;
  var delta = 0;
  var bias = initialBias;
  var i, currentValue, count;

  // Handle the basic code points.
  for (i = 0; i < input.length; i++) {
    currentValue = input[i];
    tree[i + 1] = currentValue < 0x80 ? 1 : 0;
    if (currentValue < 0x80) {
      push(output, fromCharCode(currentValue));
    } else {
      push(order, i);
    }
  }

  // Sort positions by code point, keeping repeated code points in input order.
  arraySort(order, function (a, b) {
    return input[a] - input[b] || a - b;
  });

  buildTree(tree);

  var basicLength = output.length; // number of basic code points.
  var handledCPCount = basicLength; // number of code points that have been handled;

  // Finish the basic string with a delimiter unless it's empty.
  if (basicLength) {
    push(output, delimiter);
  }

  // Handle each distinct non-basic code point without rescanning the whole label.
  var start = 0;
  while (start < order.length) {
    var m = input[order[start]];
    var end = start;
    while (end < order.length && input[order[end]] === m) end++;

    // Increase `delta` enough to advance the decoder's <n,i> state to <m,0>, but guard against overflow.
    var handledBefore = handledCPCount;
    if (m - n > floor((maxInt - delta) / (handledBefore + 1))) {
      return null;
    }

    delta += (m - n) * (handledBefore + 1);
    n = m;

    var previousCount = 0;
    for (i = start; i < end; i++) {
      // Count handled positions before this occurrence, excluding earlier occurrences of m.
      count = countBefore(tree, order[i]);
      if (count - previousCount > maxInt - delta) return null;
      delta += count - previousCount;
      previousCount = count;

      encodeDelta(delta, bias, output);
      bias = adapt(delta, handledBefore + 1, handledCPCount === basicLength);
      delta = 0;
      handledCPCount++;
    }

    // Preserve the reference algorithm's trailing increments and overflow check.
    count = handledBefore - previousCount;
    if (count > maxInt - delta) return null;
    delta += count;

    // Equal code points become handled together, after their deltas have been emitted.
    if (end < order.length) {
      for (i = start; i < end; i++) {
        addPosition(tree, order[i]);
      }
    }

    delta++;
    n++;
    start = end;
  }
  return join(output, '');
};

/**
 * Converts a basic code point into a digit/integer.
 */
var basicToDigit = function (code) {
  return code > 0x2F && code < 0x3A ? code - 22
    : code > 0x40 && code < 0x5B ? code - 0x41
    : code > 0x60 && code < 0x7B ? code - 0x61
    : base;
};

/**
 * Converts a Punycode string of ASCII-only symbols to a string of Unicode symbols.
 * Returns `null` on malformed input, overflow, or a result that is not a sequence of scalar values.
 * https://datatracker.ietf.org/doc/html/rfc3492#section-6.2
 */
var decode = function (input) {
  var inputLength = input.length;
  var basicLength = lastIndexOf(input, delimiter);
  // Decoded code points with their positions at the moment of insertion.
  var codePoints = [];
  var positions = [];
  var output = [];
  var tree = [0];
  var n = initialN;
  var i = 0;
  var bias = initialBias;
  var index, oldi, w, k, digit, t, length, step, slot, next;

  if (basicLength < 0) basicLength = 0;
  length = basicLength;

  // Decode the generalized variable-length integers after the last delimiter, if there is one.
  for (index = basicLength ? basicLength + 1 : 0; index < inputLength;) {
    oldi = i;
    w = 1;
    for (k = base; ; k += base) {
      if (index >= inputLength) return null;
      digit = basicToDigit(charCodeAt(input, index++));
      if (digit >= base || digit > floor((maxInt - i) / w)) return null;
      i += digit * w;
      t = k <= bias ? tMin : k >= bias + tMax ? tMax : k - bias;
      if (digit < t) break;
      if (w > floor(maxInt / (base - t))) return null;
      w *= base - t;
    }
    length++;
    bias = adapt(i - oldi, length, oldi === 0);
    if (floor(i / length) > maxInt - n) return null;
    n += floor(i / length);
    i %= length;
    if (n > 0x10FFFF || (n > 0xD7FF && n < 0xE000)) return null;
    push(codePoints, n);
    push(positions, i++);
  }

  // Place the code points from the last inserted one: each takes the free slot with the number
  // of its position, so nothing is shifted. The tree counts the free slots.
  for (index = 1; index <= length; index++) tree[index] = index & -index;
  for (step = 1; step << 1 <= length;) step <<= 1;
  for (index = codePoints.length - 1; index >= 0; index--) {
    slot = 0;
    k = positions[index];
    for (w = step; w; w >>= 1) {
      next = slot + w;
      if (next <= length && tree[next] <= k) {
        slot = next;
        k -= tree[next];
      }
    }
    output[slot] = ucs2encode(codePoints[index]);
    for (slot++; slot <= length; slot += slot & -slot) tree[slot]--;
  }

  // The basic code points take the remaining slots in their order.
  for (index = 0, slot = 0; index < basicLength; slot++) {
    if (output[slot] === undefined) output[slot] = fromCharCode(charCodeAt(input, index++));
  }

  return join(output, '');
};

module.exports = {
  decode: decode,
  encode: encode,
  ucs2decode: ucs2decode,
  ucs2encode: ucs2encode
};


/***/ }),
/* 107 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $ = __webpack_require__(2);
var hasIndex = __webpack_require__(61);
var createProperty = __webpack_require__(108);
var isArray = __webpack_require__(109);
var uncurryThis = __webpack_require__(18);
var aCallable = __webpack_require__(35);
var toObject = __webpack_require__(12);
var lengthOfArrayLike = __webpack_require__(65);
var deletePropertyOrThrow = __webpack_require__(110);
var toString = __webpack_require__(70);
var fails = __webpack_require__(6);
var DESCRIPTORS = __webpack_require__(5);
var internalSort = __webpack_require__(111);
var arrayMethodIsStrict = __webpack_require__(112);
var FF = __webpack_require__(113);
var IE_OR_EDGE = __webpack_require__(114);
var V8 = __webpack_require__(30);
var WEBKIT = __webpack_require__(115);

// eslint-disable-next-line es/no-object-defineproperty -- safe
var defineProperty = Object.defineProperty;
var test = [];
var nativeSort = uncurryThis(test.sort);

// IE8-
var FAILS_ON_UNDEFINED = fails(function () {
  test.sort(undefined);
});
// V8 bug
var FAILS_ON_NULL = fails(function () {
  test.sort(null);
});
// Old WebKit
var STRICT_METHOD = arrayMethodIsStrict('sort');

var STABLE_SORT = !fails(function () {
  // feature detection can be too slow, so check engines versions
  if (V8) return V8 < 70;
  if (FF && FF > 3) return;
  if (IE_OR_EDGE) return true;
  if (WEBKIT) return WEBKIT < 603;

  var result = '';
  var code, chr, value, index;

  // generate an array with more 512 elements (Chakra and old V8 fails only in this case)
  for (code = 65; code < 76; code++) {
    chr = String.fromCharCode(code);

    switch (code) {
      case 66: case 69: case 70: case 72: value = 3; break;
      case 68: case 71: value = 4; break;
      default: value = 2;
    }

    for (index = 0; index < 47; index++) {
      test.push({ k: chr + index, v: value });
    }
  }

  test.sort(function (a, b) { return b.v - a.v; });

  for (index = 0; index < test.length; index++) {
    chr = test[index].k.charAt(0);
    if (result.charAt(result.length - 1) !== chr) result += chr;
  }

  return result !== 'DGBEFHACIJK';
});

// https://github.com/tc39/ecma262/pull/4103
// Firefox < 52 (in 46 - 51 with a non-numeric comparator; in 15 unconditionally),
// Ladybird < 2026.48.0, Hermes and Rhino access index 0 for length 1
var ACCESSES_SINGLE_ELEMENT = STABLE_SORT && DESCRIPTORS && fails(function () {
  var noop = function () { return 0; };
  // eslint-disable-next-line no-throw-literal -- needed for testing
  var descriptor = { get: function () { throw 1; } };
  var array = defineProperty([0], 0, descriptor);
  var object = defineProperty({ length: 1 }, 0, descriptor);
  nativeSort(array);
  nativeSort(array, noop);
  nativeSort(object);
  nativeSort(object, noop);
});

var FORCED = FAILS_ON_UNDEFINED || !FAILS_ON_NULL || !STRICT_METHOD || !STABLE_SORT || ACCESSES_SINGLE_ELEMENT;

var getSortCompare = function (comparefn) {
  return function (x, y) {
    if (y === undefined) return -1;
    if (x === undefined) return 1;
    if (comparefn !== undefined) return +comparefn(x, y) || 0;
    var xString = toString(x);
    var yString = toString(y);
    return xString === yString ? 0 : xString > yString ? 1 : -1;
  };
};

// `Array.prototype.sort` method
// https://tc39.es/ecma262/#sec-array.prototype.sort
$({ target: 'Array', proto: true, forced: FORCED }, {
  sort: function sort(comparefn) {
    if (comparefn !== undefined) aCallable(comparefn);

    var array = toObject(this);

    var arrayLength;
    if (!STABLE_SORT || ACCESSES_SINGLE_ELEMENT) {
      arrayLength = lengthOfArrayLike(array);
      // https://github.com/tc39/ecma262/pull/4103
      if (arrayLength < 2) return array;
    }

    if (STABLE_SORT && (!ACCESSES_SINGLE_ELEMENT || isArray(array))) {
      return comparefn === undefined ? nativeSort(array) : nativeSort(array, comparefn);
    }

    var items = [];
    var itemsLength = 0;
    var index, element;

    for (index = 0; index < arrayLength; index++) {
      if (hasIndex(array, index)) {
        element = array[index];
        // avoid prototype index accessors on the scratch array while keeping packed writes in the common case
        if (hasIndex(items, itemsLength)) createProperty(items, itemsLength, element);
        else items[itemsLength] = element;
        itemsLength++;
      }
    }

    // Safari 5.1 does not update array `length` on `Object.defineProperty`
    items.length = itemsLength;

    internalSort(items, getSortCompare(comparefn));

    index = 0;

    while (index < itemsLength) array[index] = items[index++];
    while (index < arrayLength) deletePropertyOrThrow(array, index++);

    return array;
  }
});


/***/ }),
/* 108 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var definePropertyModule = __webpack_require__(44);
var createPropertyDescriptor = __webpack_require__(10);

module.exports = function (object, key, value) {
  if (DESCRIPTORS) definePropertyModule.f(object, key, createPropertyDescriptor(0, value));
  else object[key] = value;
};


/***/ }),
/* 109 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var classof = __webpack_require__(19);

// `IsArray` abstract operation
// https://tc39.es/ecma262/#sec-isarray
// eslint-disable-next-line es/no-array-isarray -- safe
module.exports = Array.isArray || function isArray(argument) {
  return classof(argument) === 'Array';
};


/***/ }),
/* 110 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var tryToString = __webpack_require__(36);

var $TypeError = TypeError;

module.exports = function (O, P) {
  if (!delete O[P]) throw new $TypeError('Cannot delete property ' + tryToString(P) + ' of ' + tryToString(O));
};


/***/ }),
/* 111 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var arraySlice = __webpack_require__(103);

var floor = Math.floor;

// Keep increments out of subscripting to avoid a Safari 5.1 DFG JIT bug.
var sortRange = function (array, comparefn, buffer, start, end) {
  var length = end - start;
  var i, j, element, middle;
  if (length < 8) {
    // insertion sort
    for (i = start + 1; i < end; i++) {
      element = array[i];
      j = i;
      while (j > start && comparefn(array[j - 1], element) > 0) {
        array[j] = array[j - 1];
        j--;
      }
      if (j !== i) array[j] = element;
    }
  } else {
    // merge sort
    length = floor(length / 2);
    middle = start + length;
    sortRange(array, comparefn, buffer, start, middle);
    sortRange(array, comparefn, buffer, middle, end);

    // Only the left half needs a copy. Once it is exhausted the rest is already in place.
    for (i = 0; i < length; i++) buffer[i] = array[start + i];
    i = 0;
    j = middle;
    while (i < length) {
      if (j === end || comparefn(buffer[i], array[j]) <= 0) {
        array[start] = buffer[i];
        i++;
      } else {
        array[start] = array[j];
        j++;
      }
      start++;
    }
  }
};

// Both the private list and the reusable buffer must have own elements before the first comparison.
module.exports = function (array, comparefn) {
  var length = array.length;
  var buffer = length < 8 ? undefined : arraySlice(array, 0, floor(length / 2));
  sortRange(array, comparefn, buffer, 0, length);
  return array;
};


/***/ }),
/* 112 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var fails = __webpack_require__(6);

module.exports = function (METHOD_NAME, argument) {
  var method = [][METHOD_NAME];
  return !!method && fails(function () {
    // eslint-disable-next-line no-useless-call -- required for testing
    method.call(null, argument || function () { return 1; }, 1);
  });
};


/***/ }),
/* 113 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var userAgent = __webpack_require__(31);

var firefox = userAgent.match(/firefox\/(\d+)/i);

module.exports = !!firefox && +firefox[1];


/***/ }),
/* 114 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var UA = __webpack_require__(31);

module.exports = /MSIE|Trident/.test(UA);


/***/ }),
/* 115 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var userAgent = __webpack_require__(31);

var webkit = !/Ladybird\//.test(userAgent) && userAgent.match(/AppleWebKit\/(\d+)\./);

module.exports = !!webkit && +webkit[1];


/***/ }),
/* 116 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var globalThis = __webpack_require__(3);

module.exports = function (CONSTRUCTOR, METHOD) {
  var Constructor = globalThis[CONSTRUCTOR];
  var Prototype = Constructor && Constructor.prototype;
  return Prototype && Prototype[METHOD];
};


/***/ }),
/* 117 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// Generated by scripts/build-url-idna-data.mjs from the Unicode Character Database 18.0.0, do not edit.
// Each table holds the distances between the code points where the membership changes, as base 26 numbers:
// lowercase letters are the leading digits, an uppercase letter is the last one.
// All tables but `valid` are defined only on the code points of `valid`.
/* eslint-disable @stylistic/max-len -- generated data */
module.exports = {
  valid: 'gFHBBBCBBBCECDBDBXBHbHBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBDBBCBBBBBBDBBBBBBBCBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBCBBBBBBBCBBBCBDCEBCBDDCBCBBBBBCBBCBBCBDBBBCDBHKBBBBBBBBBBBBBBCBBBBBBBBBBBBBBBBBCEBDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBHCBCCBBEBBBBBBBBdTJbFGCFdNCBDJBbGBBBBBBBBDDSBbBbJIBBBBBBBBBBBBBBBBBBBBBBBBBDBCBBBCCbZbWBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBJBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBCBBBBBBBBBBBBCBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBbPbUBDCDBcFGbBEGRWBdKEdWBbWCcHCdXOcHCbXCPBbCCBBLFbGHcXBeNIbKBICCCWBHBBDECJCCCEIBIECZCDBGECCWBHBBCBCCCBBFECCDDBKBJRKDBJBDBWBHBCBFCKBDBDCBPECMHHBDBICCCWBHBCBFCJCCCDFFHFCSKCBGDDBEDCBBBCDCDDDMEFDDBECBGBOVFNBDBXBQCJBDBEHCBDBCCECKHWBDBXBKBFCJBDBEHCFDBECKBDMNBDBbZBDBGEQCbABDBSDYBJBBCHDBEGBBBIGKCDMbYBHEbDbLCBBBFBYBBBMBKCFBBBHBKECbGMBcCBEBEBEBEBEBMBDECBBFHBRBEBEBEBEBEBMBDBPBNbLgEbWbSBdUCiYBECHBBBECbPBECbHBECHBBBECPBcFBECcPCbGDbAGdIKyQBbCDdLHWJYJUMNBDBCMcACbOCKGKGLFKGdLHbRFcSKbFBMEMEBDbQCFLbSEbAGLDcKCcNBbDCLGKGOCcNPcZBgKIcIDPDbZKBcBIIbRFbSDBLBSBbCNBbIbLcMBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBFCCBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBJIGKIIIIGKIIIIBBBBBBBBBBBBBbZCEBPBJDDCIDBEOBVCCBBFBMDBIDCBCEBBBIDNBHbWBQIBbCLbHTBDBLBCCFCDBBBBBBBEBLBGEFGbWDBFBCEgACBCjOCjVWLgEbyNBdZDdXBfVCfIbWbWBBDCBBBBBBEBBCBGFBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBIBBBEBBFbTBBFBCcEIBOYJHBHBHBHBHBHBHBHBeWCEbCbABEBdFkKBBbZBBDFBdICCCCBdRGbRdSCOcSKQcUIbVBoUbqqFDcDJnKVBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBTBBBBBBBBBBBBBBBBBBBBBBBBBBBBCdMIbIBBBBBBBBBBBBBDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBIBBBBCBBBBBBBBEBBBCBBBDBBBBBBBBBBBBBBBBBBBBFBFBBBBBBBBBBBBBBBEBBBCBBBBBBBBBBBBBBBbACCbZDKGcEIcSIMGeMLbEDdABLEbHBcDJOCKCdZYbCKGCGCGJHBHBbSEJBCdGbUCKGqnSMXEbXmxMCBBBCKBBBBCCDjKBfRbHnZScMCcCIbTDbGQVCbSBpGMBbABTBCBPCObIeTFDEbTDdKBNDBbVbUfAbDDbXPbCEbKJbEFbRFbEBbLEOdEeOCKbUbKEbOIcALBbNLBPBHBCDcAMlZJWKIYBeXGCBBbSBCDBCXBcUIJbWTBCFbHDbBFbBbMcEEUCbYBCFIBDBbDCDEKHJHcMbGbNEMJcCDbDCbBFbAHEMHdCcVePbZHbUIKGQZbDICiAbFBbQBDCCQGBbMBcEIbQWbAbMbCUXJdAEbKJcKBFNZHKGcBBSIbNJdSBULSBbVcKHBBBEBPBLGcHFKGEBICCCWBHBCBFBKCCCDCBGBFHCHDFLKBBCBBbMBKBBCBBEBKBCICbDdOBFbEcUIKgKcCCbMbIcRLKGNTcGGKGUbCbBCPEXhDcIfCbZMICBCIBCBbEBCCMJKcSICbUCLbBcUIdFNcVHLdHIdKbIOKGJBbTBOKbDDbGCWBOcVHBCBbSDBBCBJIKGGBCBbLBCBGHKGbSEKGCjEZHRBbPDbDdHBPbYNbjNdYmMMlZdkZdVNbpGQWKfxRFwLkdDcGcoSvXHbFBKEdDBKGbECGKcSKKBHBVFTqQcGiWcHbGZbScXEcFHRcMFLHJkyDbKbIdReLNbjEObZlkNEBHBCBlFECJBbDDCBOFHpGdkUeDFNDJHKCEfvKiGbKDDqUGXBDIbHCbUCXJeMcIjMKdQHOIcMGfDKbYcKUMUMdJJZbsPzCPFBPdCbDbmHcMBHBBBCBDBWBBBBBBBDBBBBBBBBBBBBBDOFBBeBHBRCHBCBFdWBeIbTDOCKECmIbFRcGFBrWbQiGbREBhKbFBWICiQHBEBCBPBhPCQcXbQEKECbeFcQcYcJqSCkKbSEdWMPCPBPBbLVFbFBbGbADbJBbEcDbAdSGfYblYCRDNDiMEMEbCEcEIKGbOIbECMECOJbNnGIOCNDcTBBDSBNDMFfRBdOKBbnPclfCbGgmPBioCClbLPxYgrQhhZFmoOcgxIqtS',
  bidiR: 'ceOBBBCBCBJbLTBCBBBNbWbIDBdXPCHCKXBbEbDdLLcGJCEBDYEBJBDBHbPFbYQbQdnzSRbaMBdqAkYEiRPbMKgJGcXKsQbMGbFbHjGbQDbEOWRcSLbXEeJddvDiAdEbIHbmX',
  bidiAN: 'ckUKBCdvnFbAkSbF',
  bidiEN: 'cqIKdrkHbB',
  bidiNSM: 'bdOeIkPHkDbTBBBCBCBDcSLbWVQBdXHCGCCBEbJBbEbBdNLcGJJBYEBJBDBFbRDcHJbQcFcDBBBEIEBDHKCbDBcGBEEIBUCbAFcFBERbECDBLCcFBEIEBUCWIcGBCBBEIKLCbEBcJBMBbYBDBcDBBDFRLCbDBcGBPCUCbCCcFCEEIBUCbDBcUBHFdMBCHMIdUBCJLHcVCbBBBBBBcDOBFBCFbWJBdYEBGBCCCZCEDQENBCCGBPBbbBDbkKDbDCbECbECcPHIBCLJBgLCbIBeODECJBGDiLCCBcGBBJBBCIGNbWdGbWBBEbXJMCbGECCBDcEBBCDBBDcGICCfWDBNBHEBGBDChQcMbbSbHeoCDfLBdSbGvIEeDCbsqEEBKbGCdCCkMBDBEBZCFBfVCbASNBbMIZLbUDbWBCECCbNBcPGCCCCMBIBbVBbZBBDCCFCBBbQCIBjEBCBEBbdzSBbdPQblLBiSBfTFcmGPbOIgJCwBEcNFmFCbEFbGQcSLbXEeTBcCPbPBCCKDbXECCHBcJDbKFBIcKBMCcAJKECBdRDCBBCGBCBgBBDIVCcFCDBbLPcSGNBBBBBOCdHICDBBXBdGGBBECBCjEEGCBCbBCdHICBBCeCBBBCGBBdXBBBCEBFjZJBCjWCBBEBfOIEBbGGCCbOGCEIBJGCDbUNBChQBBDBBhTOdGWCHBCBCeSVBBcUCDBBBdKBjYCLCcAFFBBBXBhxTBGPqyYMDDdsAFcHHboIBcLEdDBbdbKCgyZcTsMCcKDRICHbEEfSDWCcxFcDEbYIBOBWVcaIfOgEHoLBcJEtOEjUCjJBCBHCFBsGHeFH',
  bidiNeutral: 'gFcDbFBrHCHOCbCBReNBeYBpNGeOCBCBBBCdMBeLBKBkIEtKCHBjLBjXIeVHrGBjQEbqOKdYBzQCmGBUbBlXGfWbIchOhDcLcWcIqMcRbABbeKBnBjWbdOiVGOHjWtXDZPBGBFDdSBdMBhObMkoGcMbguIcDmODdVBKCeYbIdYBgDEMCcGEbdACbelBwBcRCbaWBcKcZDRcvUBuRHvMBnPJoNUcgWNdoQbDbehCBbiwZbdMbcTCVcODBhEdJcxLbDczQBenOwEcJDcJBgWcbYBboQ',
  mark: 'dkTBcDBCDIEBCbYCcGDGGKBbRBcGDcOBcGDIEcBCcGBBBGGKBdYCBMKBbPDcJEcJCcGOJCbCBOCcGDFHKBbQCcXDGISCmSCcLBgPCEBGBCCZCKDCHVCCGCBKDclSBbEBeZBHIBCnIECJBGiQCcGBBBJBBCIGfPBbWBELcJBbEBECCBcIBCDBBDCbWIICgPBVBhhECbtlBCCBdKCbYQfMCbVBbWCECCDeGCCCYBbTBBBeFBCCFBjDCBCBCBBblxJBBBeXBbTDECeLBYCcHBbWDJCNBdPDDCBBgODbFCcGCBNJBKCdGDHMBBdXDICDBeCDGBBECBjDDGECBeJDICBBeFBBCGBdZBBCEBkBDJBjNJEBCBBBfMDIEEBbICbWBbDCcKBhTBDBBBhRBOCeBBHBCBiFFECBBnMCMBbWCICBByyYDfjGcDeACbkxNCGGiNDMBbGC',
  transparent: 'evNBGBfmHBBBFBdsmMCvUBczqXB',
  joiningL: 'cluOBblgKBJBvGBsEWiMB',
  joiningR: 'ciKEBBBBFEVBbODUSbMBCJBBBBCCBBYCbGBEFEBJBBBBBCBbDBLDPCEBBCDChQBFCBBKBBDOBBbALBbBDBBCCGBdtsTBBBBCDFKBDBCBKBfPBBDDBCBBCBBXEoJBpZBeIBbGBbFCcKDCCCBECFB',
  joiningD: 'ciIBFBBBBFENBHBCbJCJPSbMBCJBBBBCbODCBSDFEBJBBBBBCbFLDPCEBBCDCGcWbHdIFCBBKBBKBBECBbDBCFBBQKFCCGBPfuCBYdLObIBBccjTbYblfYFOEBFBDKEfPBBBDDBCBBCBbCCnAbHBBpZCBCeADBRMDbCECMbUBBCEBCCBCBBCBFBdehZbI',
  virama: 'dnPBeXBeXBeXBeXBeXBeXBeXBeFCQBeUBeHBeXBhTBgYCcpLCbEBgBBzDBiTBdXCcSCgqTBbukKBbLBfVBfMBeEBlXBjMBbjsRBchIBbPBOBcFBeRCfJBeMBgYBdUBeYDeJBeXBjSBeXBeOBeMBkJBjZCgFBdFBSBdDBqFBkACdDBqJCyzCB',
  // normalization-sensitive code points by the Unicode version that added them, from the oldest one
  sensitive: [
    'dkPBgsEOvYCjDPdgxLHbuGBfTFcvACcdCBjJBhLCgWCdDBBBIBDDJBOPmDBIGDCjBBIEDCeWBbgbWFcHHbevNBqtDH',
    'djNBchtABbheDChlABcaYB',
    'diYOhzTBdpgWBDBdaMBcwdKbRdlPH',
    'faHCgiREdrnMBSBdDBbaEBBC',
    'daRBiFBlMBdudPEuWLbmOBlEBblYCcaUB',
    'fpABdxeJBcxmLHqVE',
    'kdJCcboLBbmvECdzNBEBCBECEBbgvKC',
    'dgQIbQJbhPBecUBbkDObfFBdnmDEjABdbqBB',
    'dyqFDgeBCcvfGBbqYE',
    'dgPBdrwZBIBHBJBcwAFchWEFHbMBCBGIEDbdhDMFBeqDBDEbtqPC',
    'kdZPCMdolACddtVBCBHCFB',
    'ceYChzOCMFdojAFbGKcvnXClJDICCBbGC'
  ],
  // a combining mark of each of those versions
  sentinels: [
    '\u08FF',
    '\u08E3',
    '\u08D4',
    '\u0D3B',
    '\u07FD',
    '\u0EBA',
    '\u1ABF',
    '\u0898',
    '\uD803\uDEFD',
    '\u0897',
    '\u1ACF',
    '\u05C8'
  ]
};


/***/ }),
/* 118 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// TODO: in core-js@4, replace the direct /modules/ require with an implicit dependency
__webpack_require__(119);
var getBuiltIn = __webpack_require__(23);
var uncurryThis = __webpack_require__(18);
var toUSVString = __webpack_require__(120);

var fromCharCode = String.fromCharCode;
var fromCodePoint = getBuiltIn('String', 'fromCodePoint');
var $encodeURIComponent = encodeURIComponent;
var $parseInt = parseInt;
var charAt = uncurryThis(''.charAt);
var stringSlice = uncurryThis(''.slice);
var exec = uncurryThis(/./.exec);

var FALLBACK_REPLACER = '\uFFFD';
var VALID_HEX = /^[0-9a-f]+$/i;

var parseHexOctet = function (string, start) {
  var substr = stringSlice(string, start, start + 2);
  if (!exec(VALID_HEX, substr)) return NaN;

  return $parseInt(substr, 16);
};

// https://url.spec.whatwg.org/#percent-decode
/* eslint-disable max-depth -- ok */
var decode = function (input) {
  var length = input.length;
  var result = '';
  var i = 0;

  while (i < length) {
    var decodedChar = charAt(input, i);

    if (decodedChar === '%') {
      if (charAt(input, i + 1) === '%' || i + 3 > length) {
        result += '%';
        i++;
        continue;
      }

      var octet = parseHexOctet(input, i + 1);

      // eslint-disable-next-line no-self-compare -- NaN check
      if (octet !== octet) {
        result += decodedChar;
        i++;
        continue;
      }

      i += 2;

      if (octet < 0x80) {
        decodedChar = fromCharCode(octet);
      } else {
        // https://encoding.spec.whatwg.org/#utf-8-decoder - valid leading bytes
        if (octet < 0xC2 || octet > 0xF4) {
          result += FALLBACK_REPLACER;
          i++;
          continue;
        }

        var byteSequenceLength = octet < 0xE0 ? 2 : octet < 0xF0 ? 3 : 4;
        var codePoint = octet & (0x7F >> byteSequenceLength);
        var sequenceIndex = 1;

        while (sequenceIndex < byteSequenceLength) {
          i++;
          if (i + 3 > length || charAt(input, i) !== '%') break;

          var nextByte = parseHexOctet(input, i + 1);

          // eslint-disable-next-line no-self-compare -- NaN check
          if (nextByte !== nextByte || nextByte > 191 || nextByte < 128) break;

          // https://encoding.spec.whatwg.org/#utf-8-decoder - position-specific byte ranges
          // Reject overlong encodings, surrogates, and code points above U+10FFFF.
          if (sequenceIndex === 1) {
            if (octet === 0xE0 && nextByte < 0xA0) break;
            if (octet === 0xED && nextByte > 0x9F) break;
            if (octet === 0xF0 && nextByte < 0x90) break;
            if (octet === 0xF4 && nextByte > 0x8F) break;
          }

          codePoint = codePoint << 6 | nextByte & 0x3F;
          i += 2;
          sequenceIndex++;
        }

        if (sequenceIndex !== byteSequenceLength) {
          result += FALLBACK_REPLACER;
          continue;
        }

        decodedChar = fromCodePoint(codePoint);
      }
    }

    result += decodedChar;
    i++;
  }

  return result;
};
/* eslint-enable max-depth -- ok */

// https://url.spec.whatwg.org/#string-percent-encode-after-encoding
// a lone surrogate is the only input `encodeURIComponent` throws on, and the UTF-8
// encoder replaces it - so the throw selects the slow path instead of a per-call scan
var encode = function (input) {
  try {
    return $encodeURIComponent(input);
  } catch (error) {
    return $encodeURIComponent(toUSVString(input));
  }
};

module.exports = {
  decode: decode,
  encode: encode
};


/***/ }),
/* 119 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $ = __webpack_require__(2);
var fails = __webpack_require__(6);
var uncurryThis = __webpack_require__(18);
var toAbsoluteIndex = __webpack_require__(62);

var $RangeError = RangeError;
var fromCharCode = String.fromCharCode;
// eslint-disable-next-line es/no-string-fromcodepoint -- required for testing
var $fromCodePoint = String.fromCodePoint;
var join = uncurryThis([].join);

var FORCED = fails(function () {
  var counter = 0;
  // Rhino converts each argument twice
  $fromCodePoint({ valueOf: function () { return counter++; } });
  // `.length` should be 1, but it is 0 in FF29-34
  return counter !== 1 || $fromCodePoint.length !== 1;
});

// `String.fromCodePoint` method
// https://tc39.es/ecma262/#sec-string.fromcodepoint
$({ target: 'String', stat: true, arity: 1, forced: FORCED }, {
  // eslint-disable-next-line no-unused-vars -- required for `.length`
  fromCodePoint: function fromCodePoint(x) {
    var elements = [];
    var length = arguments.length;
    var i = 0;
    var code;
    while (length > i) {
      code = +arguments[i];
      if (toAbsoluteIndex(code, 0x10FFFF) !== code) throw new $RangeError(code + ' is not a valid code point');
      elements[i++] = code < 0x10000
        ? fromCharCode(code)
        : fromCharCode(((code -= 0x10000) >> 10) + 0xD800, code % 0x400 + 0xDC00);
    } return join(elements, '');
  }
});


/***/ }),
/* 120 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// TODO: in core-js@4, replace the direct /modules/ require with an implicit dependency
__webpack_require__(121);
var uncurryThis = __webpack_require__(18);
var getBuiltInPrototypeMethod = __webpack_require__(116);
var toString = __webpack_require__(70);

var toWellFormed = uncurryThis(getBuiltInPrototypeMethod('String', 'toWellFormed'));

// Web IDL `USVString` conversion
// https://webidl.spec.whatwg.org/#es-USVString
module.exports = function (argument) {
  return toWellFormed(toString(argument));
};


/***/ }),
/* 121 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $ = __webpack_require__(2);
var call = __webpack_require__(7);
var uncurryThis = __webpack_require__(18);
var requireObjectCoercible = __webpack_require__(15);
var toString = __webpack_require__(70);
var fails = __webpack_require__(6);

var charCodeAt = uncurryThis(''.charCodeAt);
var stringSlice = uncurryThis(''.slice);
// eslint-disable-next-line es/no-string-prototype-towellformed -- safe
var $toWellFormed = ''.toWellFormed;
var REPLACEMENT_CHARACTER = '\uFFFD';

// Safari bug
var TO_STRING_CONVERSION_BUG = $toWellFormed && fails(function () {
  return call($toWellFormed, 1) !== '1';
});

// `String.prototype.toWellFormed` method
// https://tc39.es/ecma262/#sec-string.prototype.towellformed
$({ target: 'String', proto: true, forced: TO_STRING_CONVERSION_BUG }, {
  toWellFormed: function toWellFormed() {
    var S = toString(requireObjectCoercible(this));
    if (TO_STRING_CONVERSION_BUG) return call($toWellFormed, S);
    var length = S.length;
    var result = '';
    var start = 0;
    for (var i = 0; i < length; i++) {
      var charCode = charCodeAt(S, i);
      if ((charCode & 0xF800) !== 0xD800) continue;
      if (charCode < 0xDC00 && i + 1 < length && (charCodeAt(S, i + 1) & 0xFC00) === 0xDC00) {
        i++;
      } else {
        result += stringSlice(S, start, i) + REPLACEMENT_CHARACTER;
        start = i + 1;
      }
    } return start ? result + stringSlice(S, start) : S;
  }
});


/***/ }),
/* 122 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var defineProperty = __webpack_require__(44).f;
var hasOwn = __webpack_require__(24);
var wellKnownSymbol = __webpack_require__(38);

var TO_STRING_TAG = wellKnownSymbol('toStringTag');

module.exports = function (target, TAG, STATIC) {
  if (target && !STATIC) target = target.prototype;
  if (target && !hasOwn(target, TO_STRING_TAG)) {
    defineProperty(target, TO_STRING_TAG, { configurable: true, value: TAG });
  }
};


/***/ }),
/* 123 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// TODO: in core-js@4, replace the direct /modules/ requires with implicit dependencies
__webpack_require__(124);
__webpack_require__(131);
var $ = __webpack_require__(2);
var globalThis = __webpack_require__(3);
var getBuiltIn = __webpack_require__(23);
var call = __webpack_require__(7);
var uncurryThis = __webpack_require__(18);
var uncurryThisAccessor = __webpack_require__(85);
var DESCRIPTORS = __webpack_require__(5);
var fails = __webpack_require__(6);
var USE_NATIVE_URL = __webpack_require__(97);
var patchBody = __webpack_require__(132);
var percentCoding = __webpack_require__(118);
var defineBuiltIn = __webpack_require__(47);
var defineBuiltInAccessor = __webpack_require__(88);
var defineBuiltIns = __webpack_require__(137);
var setToStringTag = __webpack_require__(122);
var createIteratorConstructor = __webpack_require__(128);
var InternalStateModule = __webpack_require__(51);
var anInstance = __webpack_require__(89);
var hasOwn = __webpack_require__(24);
var propertyIsEnumerableModule = __webpack_require__(9);
var bind = __webpack_require__(98);
var anObject = __webpack_require__(46);
var isObject = __webpack_require__(13);
var toUSVString = __webpack_require__(120);
var create = __webpack_require__(78);
var getPrototypeOf = __webpack_require__(82);
var setPrototypeOf = __webpack_require__(84);
var getIterator = __webpack_require__(138);
var getIteratorMethod = __webpack_require__(139);
var createIterResultObject = __webpack_require__(130);
var validateArgumentsLength = __webpack_require__(71);
var wellKnownSymbol = __webpack_require__(38);
var arraySort = __webpack_require__(111);

var ITERATOR = wellKnownSymbol('iterator');
var URL_SEARCH_PARAMS = 'URLSearchParams';
var URL_SEARCH_PARAMS_ITERATOR = URL_SEARCH_PARAMS + 'Iterator';
var setInternalState = InternalStateModule.set;
var hasInternalState = InternalStateModule.has;
var getInternalParamsState = InternalStateModule.getterFor(URL_SEARCH_PARAMS);
var getInternalIteratorState = InternalStateModule.getterFor(URL_SEARCH_PARAMS_ITERATOR);
var percentDecode = percentCoding.decode;
var percentEncode = percentCoding.encode;

var ownKeys = getBuiltIn('Reflect', 'ownKeys');
var TypeError = globalThis.TypeError;
var NativeURL = globalThis.URL;
var NativeURLSearchParams = globalThis.URLSearchParams;
var NativeURLSearchParamsPrototype = NativeURLSearchParams && NativeURLSearchParams.prototype;
var charAt = uncurryThis(''.charAt);
var exec = uncurryThis(/./.exec);
var indexOf = uncurryThis(''.indexOf);
var join = uncurryThis([].join);
var push = uncurryThis([].push);
var replace = uncurryThis(''.replace);
var shift = uncurryThis([].shift);
var split = uncurryThis(''.split);
var stringSlice = uncurryThis(''.slice);

// Native APIs that take `URLSearchParams`, like `fetch`, recognize only native objects. Where the engine has
// a usable native `URLSearchParams`, an instance is a native object that inherits from the polyfill and whose
// internal list follows the list of the polyfill.
var nativeAppend, nativeDelete, nativeSet, nativeSort, NATIVE_DELETE_BY_VALUE;
var NATIVE_CARRIER = !!setPrototypeOf && !fails(function () {
  var params = new NativeURLSearchParams();
  nativeAppend = uncurryThis(NativeURLSearchParamsPrototype.append);
  nativeDelete = uncurryThis(NativeURLSearchParamsPrototype['delete']);
  nativeSet = uncurryThis(NativeURLSearchParamsPrototype.set);
  nativeAppend(params, 'a', '1');
  nativeAppend(params, 'b', ' +');
  nativeAppend(params, 'a', '2');
  // `set` of Firefox 29-34 leaves the other entries of the name
  nativeSet(params, 'a', '3');
  // an object with an internal state is an instance of the polyfill of another copy of core-js
  if (hasInternalState(params) || String(params) !== 'a=3&b=+%2B') return true;
  // optional native methods: without them the native list is rewritten
  nativeAppend(params, 'b', '4');
  nativeDelete(params, 'b', '4');
  NATIVE_DELETE_BY_VALUE = String(params) === 'a=3&b=+%2B';
  if (NativeURLSearchParamsPrototype.sort) nativeSort = uncurryThis(NativeURLSearchParamsPrototype.sort);
});

// `searchParams` of a URL can be replaced as a whole, and a native list can be emptied only entry by entry.
// Where a native `URL` keeps its `searchParams` in line with its query, the instance is `searchParams` of
// an own native `URL`, and the native `search` setter can replace its list in one operation.
var NATIVE_URL = 'http://a';
var nativeGetSearchParams, nativeSetSearch, stringifyBrokenCarrier;
var NATIVE_URL_CARRIER = NATIVE_CARRIER && !fails(function () {
  var url = new NativeURL(NATIVE_URL);
  nativeGetSearchParams = uncurryThisAccessor(NativeURL.prototype, 'searchParams', 'get');
  nativeSetSearch = uncurryThisAccessor(NativeURL.prototype, 'search', 'set');
  var params = nativeGetSearchParams(url);
  nativeSetSearch(url, 'b=1&a=+%2B');
  if (hasInternalState(params) || String(params) !== 'b=1&a=+%2B') return true;
  if (!USE_NATIVE_URL) {
    // Chromium before 116 corrupts percent-encoded Unicode noncharacters while it parses a query, so a native list
    // written by the `search` setter differs from the list of the polyfill, and native consumers of the instance,
    // like `fetch`, send the corrupted entries. Native mutators keep those characters, and the native
    // serializer shows the list that the consumers read.
    // https://issues.chromium.org/issues/40256685
    nativeSetSearch(url, 'c=%EF%BF%BF');
    if (String(params) !== 'c=%EF%BF%BF') stringifyBrokenCarrier = uncurryThis(NativeURLSearchParamsPrototype.toString);
  }
  nativeSetSearch(url, '');
  return String(params) !== '';
});

var plus = /\+/g;
// Unicode noncharacters in a serialized list: U+FDD0-FDEF and the last two code points of each plane.
var encodedNoncharacter = /%EF%B7%[9A][0-9A-F]|(?:%EF|%F[0-4]%[89AB]F)%BF%B[EF]/;

// https://url.spec.whatwg.org/#urlencoded-parsing - `+` decodes to a space
var decodeQueryComponent = function (input) {
  return percentDecode(replace(input, plus, ' '));
};

var find = /[!'()~]|%20/g;

var replacements = {
  '!': '%21',
  "'": '%27',
  '(': '%28',
  ')': '%29',
  '~': '%7E',
  '%20': '+'
};

var replacer = function (match) {
  return replacements[match];
};

var serialize = function (it) {
  return replace(percentEncode(it), find, replacer);
};

var URLSearchParamsIterator = createIteratorConstructor(function Iterator(params, kind) {
  setInternalState(this, {
    type: URL_SEARCH_PARAMS_ITERATOR,
    target: getInternalParamsState(params).entries,
    index: 0,
    kind: kind
  });
}, URL_SEARCH_PARAMS, function next() {
  var state = getInternalIteratorState(this);
  var target = state.target;
  var index = state.index;
  // Web IDL iterators can yield new entries after returning done.
  if (index >= target.length) return createIterResultObject(undefined, true);
  state.index++;
  var entry = target[index];
  switch (state.kind) {
    case 'keys': return createIterResultObject(entry.key, false);
    case 'values': return createIterResultObject(entry.value, false);
  } return createIterResultObject([entry.key, entry.value], false);
}, true);

var URLSearchParamsState = function (init) {
  this.entries = [];
  this.url = null;

  if (init !== undefined) {
    if (isObject(init)) this.parseObject(init);
    else {
      var query = toUSVString(init);
      this.parseQuery(charAt(query, 0) === '?' ? stringSlice(query, 1) : query);
    }
  }
};

URLSearchParamsState.prototype = {
  type: URL_SEARCH_PARAMS,
  bindURL: function (url) {
    this.url = url;
    this.update();
  },
  // `searchParams` of a URL: the instance is made at the first access to it
  getFacade: function () {
    var that = this.facade;
    if (!that) {
      that = NATIVE_URL_CARRIER
        ? setPrototypeOf(nativeGetSearchParams(this.carrier = new NativeURL(NATIVE_URL)), URLSearchParamsPrototype)
        : create(URLSearchParamsPrototype);
      setInternalState(that, this);
      this.fill();
      if (!DESCRIPTORS) that.size = this.entries.length;
    } return that;
  },
  parseObject: function (object) {
    var entries = this.entries;
    var iteratorMethod = getIteratorMethod(object);
    var index = 0;
    var iterator, next, step, entryIterator, entryNext, pair;

    if (iteratorMethod !== undefined) {
      var sequence = [];
      iterator = getIterator(object, iteratorMethod);
      next = iterator.next;
      while (!(step = anObject(call(next, iterator))).done) {
        pair = [];
        entryIterator = getIterator(anObject(step.value));
        entryNext = entryIterator.next;
        while (!(step = anObject(call(entryNext, entryIterator))).done) {
          push(pair, toUSVString(step.value));
        }
        push(sequence, pair);
      }
      // Web IDL converts the entire sequence before URLSearchParams checks pair lengths.
      while (index < sequence.length) {
        pair = sequence[index++];
        if (pair.length !== 2) throw new TypeError('Expected sequence with length 2');
        push(entries, { key: pair[0], value: pair[1] });
      }
    } else {
      var keys = ownKeys(object);
      // prefix keys since Safari <= 5.1 has a special own `__proto__` property even on `create(null)`
      var record = create(null);
      var key, value, stringKey, recordKey;
      while (keys.length > index) {
        key = keys[index++];
        if (call(propertyIsEnumerableModule.f, object, key)) {
          stringKey = toUSVString(key);
          value = toUSVString(object[key]);
          recordKey = '$' + stringKey;
          // different property keys can become the same USVString
          if (hasOwn(record, recordKey)) record[recordKey].value = value;
          else push(entries, record[recordKey] = { key: stringKey, value: value });
        }
      }
    }
  },
  parseQuery: function (query) {
    if (query) {
      var entries = this.entries;
      var attributes = split(query, '&');
      var index = 0;
      var attribute, entry;
      while (index < attributes.length) {
        attribute = attributes[index++];
        if (attribute.length) {
          entry = split(attribute, '=');
          push(entries, {
            key: decodeQueryComponent(shift(entry)),
            value: decodeQueryComponent(join(entry, '='))
          });
        }
      }
    }
  },
  serialize: function () {
    var entries = this.entries;
    var result = [];
    var index = 0;
    var entry;
    while (index < entries.length) {
      entry = entries[index++];
      push(result, serialize(entry.key) + '=' + serialize(entry.value));
    } return join(result, '&');
  },
  update: function () {
    this.entries.length = 0;
    this.parseQuery(this.url.query);
    if (!DESCRIPTORS && this.facade) this.facade.size = this.entries.length;
    this.fill();
  },
  // writes a change of the list to the native object of the instance and to the URL: a native `method`
  // repeats the change on the native list, without it the native list is rewritten
  commit: function (method, key, value) {
    // the list of a native `URL` with the broken parser takes the change by the native `method` as well,
    // which keeps noncharacters and costs less than a repair of the rewritten list
    if (this.listed || (this.carrier && stringifyBrokenCarrier && method)) {
      // a native method could take an explicit `undefined` value for a string
      if (method === nativeDelete && value === undefined) method(this.facade, key);
      else if (method) method(this.facade, key, value);
      else {
        // after a removal by value, the native list still has the removed entries of `key`
        if (key !== undefined) nativeDelete(this.facade, key);
        this.clear();
        this.fill();
      }
    }
    this.updateURL();
  },
  // a list that a mutator left as it was still updates its URL
  updateURL: function () {
    if (this.url) {
      this.url.update();
      if (this.carrier) {
        // the query of the URL is the serialized list
        var query = this.url.query || '';
        // With the broken parser, the native list is rewritten only when it differs from the list: a native
        // method repeated the change in another way or is absent, or a native mutator was called on the instance
        // directly, without the polyfill.
        if (!stringifyBrokenCarrier || stringifyBrokenCarrier(this.facade) !== query) this.fill(query);
      }
    }
  },
  // empties the native list kept by its methods, it has the keys of the entries
  clear: function () {
    var entries = this.entries;
    var index = 0;
    while (index < entries.length) nativeDelete(this.facade, entries[index++].key);
  },
  // writes the entries to the native list: emptied, or of a native `URL`
  fill: function (query) {
    var entries = this.entries;
    var index = 0;
    var entry, i;
    if (this.carrier) {
      if (query === undefined) query = this.serialize();
      // the setter writes the whole list at once, and only the broken parser corrupts noncharacters in it
      if (!stringifyBrokenCarrier || !exec(encodedNoncharacter, query)) return nativeSetSearch(this.carrier, query);
      var fields = split(query, '&');
      var repeated = create(null);
      var fixes = [];
      for (i = 0; i < entries.length; i++) {
        var key = entries[i].key;
        repeated[key] = hasOwn(repeated, key);
      }
      // Only the parser puts an entry in the middle of a native list, so the setter still writes the entries
      // up to the first one that cannot be repaired afterwards. A native `set` repairs the value of a unique name
      // in place. It cannot rename an entry or address one of the entries of a repeated name: from such an entry
      // on, the rest of the list is appended in order. Each native mutator of the list of a URL serializes
      // the whole list, so a long rest is slow.
      for (; index < entries.length; index++) {
        var match = exec(encodedNoncharacter, fields[index]);
        if (!match) continue;
        entry = entries[index];
        if (match.index < indexOf(fields[index], '=') || repeated[entry.key]) break;
        push(fixes, entry);
      }
      fields.length = index;
      nativeSetSearch(this.carrier, index === entries.length ? query : join(fields, '&'));
      for (i = 0; i < fixes.length; i++) {
        entry = fixes[i];
        nativeSet(this.facade, entry.key, entry.value);
      }
    } else if (!this.listed) return;
    while (index < entries.length) {
      entry = entries[index++];
      nativeAppend(this.facade, entry.key, entry.value);
    }
  }
};

// `URLSearchParams` constructor
// https://url.spec.whatwg.org/#interface-urlsearchparams
var URLSearchParamsConstructor = function URLSearchParams(/* init */) {
  var that = anInstance(this, URLSearchParamsPrototype);
  var init = arguments.length > 0 ? arguments[0] : undefined;
  var state = new URLSearchParamsState(init);
  // the prototype of the created object is kept for subclasses
  if (NATIVE_CARRIER) that = setPrototypeOf(new NativeURLSearchParams(), getPrototypeOf(that));
  setInternalState(that, state);
  state.listed = NATIVE_CARRIER;
  state.fill();
  if (!DESCRIPTORS) that.size = state.entries.length;
  return that;
};

var URLSearchParamsPrototype = URLSearchParamsConstructor.prototype;
// some engines look for the native prototype in the prototype chain of an object
if (NATIVE_CARRIER) setPrototypeOf(URLSearchParamsPrototype, NativeURLSearchParamsPrototype);

defineBuiltIns(URLSearchParamsPrototype, {
  // `URLSearchParams.prototype.append` method
  // https://url.spec.whatwg.org/#dom-urlsearchparams-append
  append: function append(name, value) {
    var state = getInternalParamsState(this);
    validateArgumentsLength(arguments.length, 2);
    var key = toUSVString(name);
    var val = toUSVString(value);
    push(state.entries, { key: key, value: val });
    if (!DESCRIPTORS) this.size = state.entries.length;
    state.commit(nativeAppend, key, val);
  },
  // `URLSearchParams.prototype.delete` method
  // https://url.spec.whatwg.org/#dom-urlsearchparams-delete
  'delete': function (name /* , value */) {
    var state = getInternalParamsState(this);
    var length = validateArgumentsLength(arguments.length, 1);
    var entries = state.entries;
    var key = toUSVString(name);
    var $value = length < 2 ? undefined : arguments[1];
    var value = $value === undefined ? $value : toUSVString($value);
    var index = 0;
    var writeIndex = 0;
    var remains = false;
    while (index < entries.length) {
      var entry = entries[index++];
      if (entry.key !== key || (value !== undefined && entry.value !== value)) {
        entries[writeIndex++] = entry;
        if (entry.key === key) remains = true;
      }
    }
    var changed = writeIndex < entries.length;
    entries.length = writeIndex;
    if (!DESCRIPTORS) this.size = entries.length;
    if (!changed) state.updateURL();
    // a removal by value that leaves no entry of the key is a removal by name
    else state.commit(!remains || NATIVE_DELETE_BY_VALUE ? nativeDelete : undefined, key, remains ? value : undefined);
  },
  // `URLSearchParams.prototype.get` method
  // https://url.spec.whatwg.org/#dom-urlsearchparams-get
  get: function get(name) {
    var entries = getInternalParamsState(this).entries;
    validateArgumentsLength(arguments.length, 1);
    var key = toUSVString(name);
    var index = 0;
    for (; index < entries.length; index++) {
      if (entries[index].key === key) return entries[index].value;
    }
    return null;
  },
  // `URLSearchParams.prototype.getAll` method
  // https://url.spec.whatwg.org/#dom-urlsearchparams-getall
  getAll: function getAll(name) {
    var entries = getInternalParamsState(this).entries;
    validateArgumentsLength(arguments.length, 1);
    var key = toUSVString(name);
    var result = [];
    var index = 0;
    for (; index < entries.length; index++) {
      if (entries[index].key === key) push(result, entries[index].value);
    }
    return result;
  },
  // `URLSearchParams.prototype.has` method
  // https://url.spec.whatwg.org/#dom-urlsearchparams-has
  has: function has(name /* , value */) {
    var entries = getInternalParamsState(this).entries;
    var length = validateArgumentsLength(arguments.length, 1);
    var key = toUSVString(name);
    var $value = length < 2 ? undefined : arguments[1];
    var value = $value === undefined ? $value : toUSVString($value);
    var index = 0;
    while (index < entries.length) {
      var entry = entries[index++];
      if (entry.key === key && (value === undefined || entry.value === value)) return true;
    }
    return false;
  },
  // `URLSearchParams.prototype.set` method
  // https://url.spec.whatwg.org/#dom-urlsearchparams-set
  set: function set(name, value) {
    var state = getInternalParamsState(this);
    validateArgumentsLength(arguments.length, 2);
    var entries = state.entries;
    var found = false;
    var key = toUSVString(name);
    var val = toUSVString(value);
    var index = 0;
    var writeIndex = 0;
    var entry;
    for (; index < entries.length; index++) {
      entry = entries[index];
      if (entry.key === key) {
        if (found) continue;
        found = true;
        entry.value = val;
      }
      entries[writeIndex++] = entry;
    }
    entries.length = writeIndex;
    if (!found) push(entries, { key: key, value: val });
    if (!DESCRIPTORS) this.size = entries.length;
    state.commit(nativeSet, key, val);
  },
  // `URLSearchParams.prototype.sort` method
  // https://url.spec.whatwg.org/#dom-urlsearchparams-sort
  sort: function sort() {
    var state = getInternalParamsState(this);
    var entries = state.entries;
    var index = 1;
    // the sort is stable: it leaves a list that is already in order as it is
    while (index < entries.length && entries[index - 1].key <= entries[index].key) index++;
    if (index >= entries.length) return state.updateURL();
    arraySort(entries, function (a, b) {
      return a.key > b.key ? 1 : -1;
    });
    state.commit(nativeSort);
  },
  // `URLSearchParams.prototype.forEach` method
  forEach: function forEach(callback /* , thisArg */) {
    var entries = getInternalParamsState(this).entries;
    var boundFunction = bind(callback, arguments.length > 1 ? arguments[1] : undefined);
    var index = 0;
    var entry;
    while (index < entries.length) {
      entry = entries[index++];
      boundFunction(entry.value, entry.key, this);
    }
  },
  // `URLSearchParams.prototype.keys` method
  keys: function keys() {
    return new URLSearchParamsIterator(this, 'keys');
  },
  // `URLSearchParams.prototype.values` method
  values: function values() {
    return new URLSearchParamsIterator(this, 'values');
  },
  // `URLSearchParams.prototype.entries` method
  entries: function entries() {
    return new URLSearchParamsIterator(this, 'entries');
  }
}, { enumerable: true });

// `URLSearchParams.prototype[@@iterator]` method
defineBuiltIn(URLSearchParamsPrototype, ITERATOR, URLSearchParamsPrototype.entries, { name: 'entries' });

// `URLSearchParams.prototype.toString` method
// https://url.spec.whatwg.org/#urlsearchparams-stringification-behavior
defineBuiltIn(URLSearchParamsPrototype, 'toString', function toString() {
  return getInternalParamsState(this).serialize();
}, { enumerable: true });

// `URLSearchParams.prototype.size` getter
// https://url.spec.whatwg.org/#dom-urlsearchparams-size
if (DESCRIPTORS) defineBuiltInAccessor(URLSearchParamsPrototype, 'size', {
  get: function size() {
    return getInternalParamsState(this).entries.length;
  },
  configurable: true,
  enumerable: true
});

setToStringTag(URLSearchParamsConstructor, URL_SEARCH_PARAMS);

// Initialize lazy native BodyInit consumers before replacing the constructor they use for brand checks.
if (!USE_NATIVE_URL) patchBody(NATIVE_URL_CARRIER);

$({ global: true, constructor: true, forced: !USE_NATIVE_URL }, {
  URLSearchParams: URLSearchParamsConstructor
});

// the state of `searchParams` of the `URL` polyfill
module.exports = URLSearchParamsState;


/***/ }),
/* 124 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var toIndexedObject = __webpack_require__(11);
var lengthOfArrayLike = __webpack_require__(65);
var addToUnscopables = __webpack_require__(125);
var Iterators = __webpack_require__(126);
var InternalStateModule = __webpack_require__(51);
var defineProperty = __webpack_require__(44).f;
var defineIterator = __webpack_require__(127);
var createIterResultObject = __webpack_require__(130);
var IS_PURE = __webpack_require__(27);
var DESCRIPTORS = __webpack_require__(5);

var ARRAY_ITERATOR = 'Array Iterator';
var setInternalState = InternalStateModule.set;
var getInternalState = InternalStateModule.getterFor(ARRAY_ITERATOR);

// `Array.prototype.entries` method
// https://tc39.es/ecma262/#sec-array.prototype.entries
// `Array.prototype.keys` method
// https://tc39.es/ecma262/#sec-array.prototype.keys
// `Array.prototype.values` method
// https://tc39.es/ecma262/#sec-array.prototype.values
// `Array.prototype[@@iterator]` method
// https://tc39.es/ecma262/#sec-array.prototype-%symbol.iterator%
// `CreateArrayIterator` internal method
// https://tc39.es/ecma262/#sec-createarrayiterator
module.exports = defineIterator(Array, 'Array', function (iterated, kind) {
  setInternalState(this, {
    type: ARRAY_ITERATOR,
    target: toIndexedObject(iterated), // target
    index: 0,                          // next index
    kind: kind                         // kind
  });
// `%ArrayIteratorPrototype%.next` method
// https://tc39.es/ecma262/#sec-%arrayiteratorprototype%.next
}, function next() {
  var state = getInternalState(this);
  var target = state.target;
  var index = state.index;
  if (!target || index >= lengthOfArrayLike(target)) {
    state.target = null;
    return createIterResultObject(undefined, true);
  }
  state.index = index + 1;
  switch (state.kind) {
    case 'keys': return createIterResultObject(index, false);
    case 'values': return createIterResultObject(target[index], false);
  } return createIterResultObject([index, target[index]], false);
}, 'values');

var values = Iterators.Array;

// https://tc39.es/ecma262/#sec-array.prototype-%symbol.unscopables%
addToUnscopables('keys');
addToUnscopables('values');
addToUnscopables('entries');

// V8 ~ Chrome 45- bug
if (!IS_PURE && DESCRIPTORS && values.name !== 'values') try {
  defineProperty(values, 'name', { value: 'values' });
} catch (error) { /* empty */ }


/***/ }),
/* 125 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var wellKnownSymbol = __webpack_require__(38);
var create = __webpack_require__(78);
var defineProperty = __webpack_require__(44).f;

var UNSCOPABLES = wellKnownSymbol('unscopables');
var ArrayPrototype = Array.prototype;

var UNSCOPABLE = {
  configurable: true,
  enumerable: true,
  writable: true,
  value: true
};

// Array.prototype[@@unscopables]
// https://tc39.es/ecma262/#sec-array.prototype-%symbol.unscopables%
if (ArrayPrototype[UNSCOPABLES] === undefined) {
  defineProperty(ArrayPrototype, UNSCOPABLES, {
    configurable: true,
    value: create(null)
  });
}

// add a key to Array.prototype[@@unscopables]
// defineProperty keeps it in V8 fast properties mode across repeated keyed writes
module.exports = function (key) {
  defineProperty(ArrayPrototype[UNSCOPABLES], key, UNSCOPABLE);
};


/***/ }),
/* 126 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

module.exports = Object.create ? Object.create(null) : {};


/***/ }),
/* 127 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $ = __webpack_require__(2);
var call = __webpack_require__(7);
var IS_PURE = __webpack_require__(27);
var FunctionName = __webpack_require__(49);
var isCallable = __webpack_require__(14);
var createIteratorConstructor = __webpack_require__(128);
var getPrototypeOf = __webpack_require__(82);
var setPrototypeOf = __webpack_require__(84);
var setToStringTag = __webpack_require__(122);
var defineProperty = __webpack_require__(44).f;
var defineBuiltIn = __webpack_require__(47);
var wellKnownSymbol = __webpack_require__(38);
var Iterators = __webpack_require__(126);
var IteratorsCore = __webpack_require__(129);

var PROPER_FUNCTION_NAME = FunctionName.PROPER;
var CONFIGURABLE_FUNCTION_NAME = FunctionName.CONFIGURABLE;
var IteratorPrototype = IteratorsCore.IteratorPrototype;
var BUGGY_SAFARI_ITERATORS = IteratorsCore.BUGGY_SAFARI_ITERATORS;
var ITERATOR = wellKnownSymbol('iterator');
var KEYS = 'keys';
var VALUES = 'values';
var ENTRIES = 'entries';

var returnThis = function () { return this; };

module.exports = function (Iterable, NAME, IteratorConstructor, next, DEFAULT, IS_SET, FORCED) {
  createIteratorConstructor(IteratorConstructor, NAME, next);

  var getIterationMethod = function (KIND) {
    if (KIND === DEFAULT && defaultIterator) return defaultIterator;
    if (!BUGGY_SAFARI_ITERATORS && KIND && KIND in IterablePrototype) return IterablePrototype[KIND];

    switch (KIND) {
      case KEYS: return function keys() { return new IteratorConstructor(this, KIND); };
      case VALUES: return function values() { return new IteratorConstructor(this, KIND); };
      case ENTRIES: return function entries() { return new IteratorConstructor(this, KIND); };
    }

    return function () { return new IteratorConstructor(this); };
  };

  var TO_STRING_TAG = NAME + ' Iterator';
  var INCORRECT_VALUES_NAME = false;
  var IterablePrototype = Iterable.prototype;
  var nativeIterator = IterablePrototype[ITERATOR]
    || IterablePrototype['@@iterator']
    || DEFAULT && IterablePrototype[DEFAULT];
  var defaultIterator = !BUGGY_SAFARI_ITERATORS && nativeIterator || getIterationMethod(DEFAULT);
  var anyNativeIterator = NAME === 'Array' ? IterablePrototype.entries || nativeIterator : nativeIterator;
  var CurrentIteratorPrototype, methods, KEY;

  // fix native
  if (anyNativeIterator) {
    CurrentIteratorPrototype = getPrototypeOf(anyNativeIterator.call(new Iterable()));
    if (CurrentIteratorPrototype !== Object.prototype && CurrentIteratorPrototype.next) {
      if (!IS_PURE && getPrototypeOf(CurrentIteratorPrototype) !== IteratorPrototype) {
        if (setPrototypeOf) {
          setPrototypeOf(CurrentIteratorPrototype, IteratorPrototype);
        } else if (!isCallable(CurrentIteratorPrototype[ITERATOR])) {
          defineBuiltIn(CurrentIteratorPrototype, ITERATOR, returnThis);
        }
      }
      // Set @@toStringTag to native iterators
      setToStringTag(CurrentIteratorPrototype, TO_STRING_TAG, true, true);
      if (IS_PURE) Iterators[TO_STRING_TAG] = returnThis;
    }
  }

  // fix Array.prototype.{ values, @@iterator }.name in V8 / FF
  if (PROPER_FUNCTION_NAME && DEFAULT === VALUES && nativeIterator && nativeIterator.name !== VALUES) {
    if (!IS_PURE && CONFIGURABLE_FUNCTION_NAME) {
      try {
        defineProperty(nativeIterator, 'name', { value: VALUES });
      } catch (error) { /* empty */ }
    }
    if (IS_PURE || nativeIterator.name !== VALUES) {
      INCORRECT_VALUES_NAME = true;
      defaultIterator = function values() { return call(nativeIterator, this); };
    }
  }

  // export additional methods
  if (DEFAULT) {
    methods = {
      values: getIterationMethod(VALUES),
      keys: IS_SET ? defaultIterator : getIterationMethod(KEYS),
      entries: getIterationMethod(ENTRIES)
    };
    if (FORCED) for (KEY in methods) {
      if (BUGGY_SAFARI_ITERATORS || INCORRECT_VALUES_NAME || !(KEY in IterablePrototype)) {
        defineBuiltIn(IterablePrototype, KEY, methods[KEY]);
      }
    } else $({ target: NAME, proto: true, forced: BUGGY_SAFARI_ITERATORS || INCORRECT_VALUES_NAME }, methods);
  }

  // define iterator
  if ((!IS_PURE || FORCED) && IterablePrototype[ITERATOR] !== defaultIterator) {
    defineBuiltIn(IterablePrototype, ITERATOR, defaultIterator, { name: DEFAULT });
  }
  Iterators[NAME] = defaultIterator;

  return methods;
};


/***/ }),
/* 128 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var IteratorPrototype = __webpack_require__(129).IteratorPrototype;
var create = __webpack_require__(78);
var createPropertyDescriptor = __webpack_require__(10);
var makeBuiltIn = __webpack_require__(48);
var setToStringTag = __webpack_require__(122);
var Iterators = __webpack_require__(126);

var returnThis = function () { return this; };

module.exports = function (IteratorConstructor, NAME, next, ENUMERABLE_NEXT, TO_STRING_TAG) {
  TO_STRING_TAG = TO_STRING_TAG || NAME + ' Iterator';
  IteratorConstructor.prototype = create(IteratorPrototype, {
    next: createPropertyDescriptor(+!ENUMERABLE_NEXT, makeBuiltIn(next, 'next'))
  });
  setToStringTag(IteratorConstructor, TO_STRING_TAG, false, true);
  Iterators[TO_STRING_TAG] = returnThis;
  return IteratorConstructor;
};


/***/ }),
/* 129 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var fails = __webpack_require__(6);
var isCallable = __webpack_require__(14);
var isObject = __webpack_require__(13);
var create = __webpack_require__(78);
var getPrototypeOf = __webpack_require__(82);
var defineBuiltIn = __webpack_require__(47);
var wellKnownSymbol = __webpack_require__(38);
var IS_PURE = __webpack_require__(27);

var ITERATOR = wellKnownSymbol('iterator');
var BUGGY_SAFARI_ITERATORS = false;

// `%IteratorPrototype%` object
// https://tc39.es/ecma262/#sec-%iterator.prototype%-object
var IteratorPrototype, PrototypeOfArrayIteratorPrototype, arrayIterator;

/* eslint-disable es/no-array-prototype-keys -- safe */
if ([].keys) {
  arrayIterator = [].keys();
  // Safari 8 has buggy iterators w/o `next`
  if (!('next' in arrayIterator)) BUGGY_SAFARI_ITERATORS = true;
  else {
    PrototypeOfArrayIteratorPrototype = getPrototypeOf(getPrototypeOf(arrayIterator));
    if (PrototypeOfArrayIteratorPrototype !== Object.prototype) IteratorPrototype = PrototypeOfArrayIteratorPrototype;
  }
}

var NEW_ITERATOR_PROTOTYPE = !isObject(IteratorPrototype) || fails(function () {
  var test = {};
  // FF44- legacy iterators case
  return IteratorPrototype[ITERATOR].call(test) !== test;
});

if (NEW_ITERATOR_PROTOTYPE) IteratorPrototype = {};
else if (IS_PURE) IteratorPrototype = create(IteratorPrototype);

// `%IteratorPrototype%[@@iterator]()` method
// https://tc39.es/ecma262/#sec-iterator.prototype-%symbol.iterator%
if (!isCallable(IteratorPrototype[ITERATOR])) {
  defineBuiltIn(IteratorPrototype, ITERATOR, function () {
    return this;
  });
}

module.exports = {
  IteratorPrototype: IteratorPrototype,
  BUGGY_SAFARI_ITERATORS: BUGGY_SAFARI_ITERATORS
};


/***/ }),
/* 130 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// `CreateIterResultObject` abstract operation
// https://tc39.es/ecma262/#sec-createiterresultobject
module.exports = function (value, done) {
  return { value: value, done: done };
};


/***/ }),
/* 131 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $ = __webpack_require__(2);
var ownKeys = __webpack_require__(56);

// `Reflect.ownKeys` method
// https://tc39.es/ecma262/#sec-reflect.ownkeys
$({ target: 'Reflect', stat: true }, {
  ownKeys: ownKeys
});


/***/ }),
/* 132 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $ = __webpack_require__(2);
var getBuiltIn = __webpack_require__(23);
var fails = __webpack_require__(6);
var call = __webpack_require__(7);
var apply = __webpack_require__(133);
var bind = __webpack_require__(98);
var uncurryThis = __webpack_require__(18);
var InternalStateModule = __webpack_require__(51);
var anInstance = __webpack_require__(89);
var inheritIfRequired = __webpack_require__(134);
var copyConstructorProperties = __webpack_require__(55);
var isCallable = __webpack_require__(14);
var isForced = __webpack_require__(69);
var isPrototypeOf = __webpack_require__(25);
var ownKeys = __webpack_require__(56);
var hasOwn = __webpack_require__(24);
var getPrototypeOf = __webpack_require__(82);
var getOwnPropertyDescriptor = __webpack_require__(4).f;
var defineProperty = __webpack_require__(44).f;
var DESCRIPTORS = __webpack_require__(5);
var classof = __webpack_require__(135);
var isObject = __webpack_require__(13);
var $toString = __webpack_require__(70);
var toUSVString = __webpack_require__(120);
var create = __webpack_require__(78);
var createPropertyDescriptor = __webpack_require__(10);
var uncurryThisAccessor = __webpack_require__(85);
var validateArgumentsLength = __webpack_require__(71);

var NativeURLSearchParams = getBuiltIn('URLSearchParams');
var nativeParamsToString = isCallable(NativeURLSearchParams) && uncurryThis(NativeURLSearchParams.prototype.toString);

var URL_SEARCH_PARAMS = 'URLSearchParams';
var push = uncurryThis([].push);
var getState = InternalStateModule.get;

var serializeBody = function (body) {
  var state = getState(body);
  if (state.type === URL_SEARCH_PARAMS) return state.serialize();
  if (nativeParamsToString) {
    try { return nativeParamsToString(body); } catch (error) { /* empty */ }
  }
  return $toString(body);
};

var FORM_CONTENT_TYPE = 'application/x-www-form-urlencoded;charset=UTF-8';

var hasFormType = function (body) {
  return body.headers.get('content-type') === FORM_CONTENT_TYPE;
};

var patchFetch = function (NATIVE_INSTANCES) {
  var Headers = getBuiltIn('Headers');
  var NativeRequest = getBuiltIn('Request');
  var NativeResponse = getBuiltIn('Response');
  // native instances need no wrappers where the fetch API takes a native `URLSearchParams`
  if (NATIVE_INSTANCES && !fails(function () {
    var params = new NativeURLSearchParams('a=1');
    return !hasFormType(new NativeRequest('http://a', { method: 'POST', body: params })) || !hasFormType(new NativeResponse(params));
  })) return;
  if (isCallable(Headers)) {
    var ArrayBuffer = getBuiltIn('ArrayBuffer');
    var nativeFetch = getBuiltIn('fetch');
    var RequestPrototype = NativeRequest && NativeRequest.prototype;
    var HeadersPrototype = Headers.prototype;
    var headersHas = uncurryThis(HeadersPrototype.has);
    var headersSet = uncurryThis(HeadersPrototype.set);
    var ResponsePrototype = NativeResponse && NativeResponse.prototype;

    var wrapHeaders = function (init) {
      // old Chromium rejects an explicit `undefined`
      var headers = init === undefined ? new Headers() : new Headers(init);
      if (!headersHas(headers, 'content-type')) headersSet(headers, 'content-type', FORM_CONTENT_TYPE);
      return headers;
    };

    var requestHeaders = uncurryThisAccessor(RequestPrototype, 'headers', 'get');
    var requestMode = uncurryThisAccessor(RequestPrototype, 'mode', 'get');

    var getHeaders = function (request) {
      return requestHeaders ? requestHeaders(request) : request.headers;
    };

    var isRequest = function (it) {
      return !!RequestPrototype && isPrototypeOf(RequestPrototype, it)
        // an object that only inherits from the prototype is not a Request
        && !fails(function () { if (requestHeaders) requestHeaders(it); });
    };

    var requestWithOptions = function (input, init, fetch) {
      var options = init;
      var owner = DESCRIPTORS ? init : null;
      var descriptor;
      while (owner !== null && !(descriptor = getOwnPropertyDescriptor(owner, 'body'))) owner = getPrototypeOf(owner);
      var body = init.body;
      if (classof(body) === URL_SEARCH_PARAMS) {
        var headers = init.headers;
        var mode = init.mode;
        // Options without headers or mode keep those of the input Request.
        if (headers === undefined && isRequest(input)) headers = getHeaders(input);
        if (mode === undefined && (requestMode || isRequest(input))) {
          try { mode = requestMode ? requestMode(input) : input.mode; } catch (error) { /* empty */ }
        }
        // Drop an author type that is not allowed in this mode before adding the form type.
        if (mode === 'no-cors' && isCallable(NativeRequest) && isObject(headers)) {
          headers = getHeaders(new NativeRequest('http://a', { mode: mode, headers: headers }));
        }
        options = create(init, {
          body: createPropertyDescriptor(0, serializeBody(body)),
          headers: createPropertyDescriptor(0, wrapHeaders(headers))
        });
        // Early Deno ignores options when fetching a Request and drops its replacement headers.
        if (!fetch || isRequest(input)) {
          input = new NativeRequest(input, options);
          headers = getHeaders(input);
          if (!headersHas(headers, 'content-type')) headersSet(headers, 'content-type', FORM_CONTENT_TYPE);
          if (!fetch) return input;
        }
      } else if (DESCRIPTORS && (descriptor ? hasOwn(descriptor, 'get') : body !== undefined)) {
        // Cache the first body and forward existing options to the original dictionary.
        options = create(init, { body: createPropertyDescriptor(owner === init && descriptor.enumerable ? 0 : 1, body) });
        var forward = function (source, key) {
          if (hasOwn(options, key)) return;
          var property = getOwnPropertyDescriptor(source, key);
          if (property) defineProperty(options, key, {
            configurable: property.configurable,
            enumerable: source === init && property.enumerable,
            get: function () { return init[key]; },
            set: property.writable || property.set ? function (value) { init[key] = value; } : undefined
          });
        };
        for (var source = init; source !== null && source !== Object.prototype; source = getPrototypeOf(source)) {
          var keys = ownKeys(source);
          for (var i = 0; i < keys.length; i++) forward(source, keys[i]);
        }
      }
      return fetch ? fetch(input, options) : new NativeRequest(input, options);
    };

    if (isCallable(nativeFetch)) {
      var Promise = getBuiltIn('Promise');
      var promiseReject = Promise.reject;
      $({ global: true, enumerable: true, dontCallGetSet: true, forced: true }, {
        fetch: function fetch(input /* , init */) {
          try {
            validateArgumentsLength(arguments.length, 1);
            var init = arguments[1];
            if (!isObject(init)) return apply(nativeFetch, this, arguments);
            return requestWithOptions(input, init, bind(nativeFetch, this));
          } catch (error) {
            return call(promiseReject, Promise, error);
          }
        }
      });
    }

    // `useNative` must also keep the constructors of the native prototypes
    if (isCallable(NativeRequest) && isForced('Request', true)) {
      var RequestConstructor = function Request(input /* , init */) {
        anInstance(this, RequestPrototype);
        validateArgumentsLength(arguments.length, 1);
        var init = arguments[1];
        var request = isObject(init) ? requestWithOptions(input, init)
          : init === undefined ? new NativeRequest(input) : new NativeRequest(input, init);
        return inheritIfRequired(request, this, RequestConstructor);
      };

      RequestPrototype.constructor = RequestConstructor;
      RequestConstructor.prototype = RequestPrototype;
      copyConstructorProperties(RequestConstructor, NativeRequest);

      $({ global: true, constructor: true, dontCallGetSet: true, forced: true }, {
        Request: RequestConstructor
      });
    }

    if (isCallable(NativeResponse) && isForced('Response', true)) {
      var responseHeaders = uncurryThisAccessor(ResponsePrototype, 'headers', 'get');
      var responseStatus = uncurryThisAccessor(ResponsePrototype, 'status', 'get');
      var responseStatusText = uncurryThisAccessor(ResponsePrototype, 'statusText', 'get');
      var ResponseConstructor = function Response(/* body, init */) {
        anInstance(this, ResponsePrototype);
        var body = arguments[0];
        var init = arguments[1];
        // Let the native constructor reject invalid dictionaries.
        if (classof(body) === URL_SEARCH_PARAMS && (init === undefined || init === null || isObject(init))) {
          // Let the native constructor convert and validate the dictionary before extracting the body.
          // Old Chromium sets the string type for an `undefined` body.
          var response = new NativeResponse(new ArrayBuffer(0), init);
          init = {
            headers: wrapHeaders(responseHeaders ? responseHeaders(response) : response.headers),
            status: responseStatus ? responseStatus(response) : response.status,
            statusText: responseStatusText ? responseStatusText(response) : response.statusText
          };
          body = serializeBody(body);
        }
        return inheritIfRequired(arguments.length ? new NativeResponse(body, init) : new NativeResponse(), this, ResponseConstructor);
      };

      ResponsePrototype.constructor = ResponseConstructor;
      ResponseConstructor.prototype = ResponsePrototype;
      copyConstructorProperties(ResponseConstructor, NativeResponse);

      $({ global: true, constructor: true, dontCallGetSet: true, forced: true }, {
        Response: ResponseConstructor
      });
    }
  }
};

var patchXMLHttpRequest = function () {
  var XMLHttpRequest = getBuiltIn('XMLHttpRequest');
  var XHRPrototype = XMLHttpRequest && XMLHttpRequest.prototype;
  var toLowerCase = uncurryThis(''.toLowerCase);

  if (XHRPrototype && isCallable(XHRPrototype.send)) {
    var nativeOpen = XHRPrototype.open;
    var nativeSetRequestHeader = XHRPrototype.setRequestHeader;
    var nativeSend = XHRPrototype.send;
    var enforceState = InternalStateModule.enforce;

    $({ target: 'XMLHttpRequest', proto: true, enumerable: true, forced: true }, {
      open: function open(method, url) {
        var state = enforceState(this);
        var previous;
        var xhr = {};
        var args = arguments.length > 1 ? [method, url] : arguments.length ? [method] : [];
        for (var i = 2; i < arguments.length; i++) push(args, arguments[i]);
        if (args.length) args[0] = {
          toString: function () {
            var string = $toString(method);
            xhr.method = toLowerCase(string);
            return string;
          }
        };
        if (args.length > 1) {
          var index = args.length > 4 && args[4] !== undefined && args[4] !== null ? 4
            : args.length > 3 && args[3] !== undefined && args[3] !== null ? 3 : 1;
          var value = args[index];
          args[index] = {
            toString: function () {
              var string = toUSVString(value);
              // Argument conversions can still access the previous request.
              previous = state.xhr;
              state.xhr = xhr;
              return string;
            }
          };
        }
        // `open` can synchronously dispatch readystatechange, including author header changes.
        try {
          return apply(nativeOpen, this, args);
        } catch (error) {
          if (state.xhr === xhr) state.xhr = previous;
          throw error;
        }
      },
      setRequestHeader: function setRequestHeader(name, value) {
        if (arguments.length < 2) return apply(nativeSetRequestHeader, this, arguments);
        var header;
        // Convert the name once, at the native method's normal Web IDL conversion step.
        var result = call(nativeSetRequestHeader, this, {
          toString: function () { return header = $toString(name); }
        }, value);
        if (toLowerCase(header) === 'content-type') {
          var state = enforceState(this);
          (state.xhr || (state.xhr = {})).contentType = true;
        }
        return result;
      },
      send: function send(/* body */) {
        var body = arguments[0];
        if (classof(body) === URL_SEARCH_PARAMS) {
          body = serializeBody(body);
          var xhr = enforceState(this).xhr || {};
          if (!xhr.contentType && xhr.method !== 'get' && xhr.method !== 'head') {
            call(nativeSetRequestHeader, this, 'Content-Type', FORM_CONTENT_TYPE);
            xhr.contentType = true;
          }
        }
        return call(nativeSend, this, body);
      }
    });
  }
};

var patchSendBeacon = function () {
  var Navigator = getBuiltIn('Navigator');
  var NavigatorPrototype = Navigator && Navigator.prototype;
  var Blob = getBuiltIn('Blob');
  if (NavigatorPrototype && isCallable(NavigatorPrototype.sendBeacon) && isCallable(Blob)) {
    var nativeSendBeacon = NavigatorPrototype.sendBeacon;
    var getUserAgent = uncurryThisAccessor(NavigatorPrototype, 'userAgent', 'get');
    $({ target: 'Navigator', proto: true, enumerable: true, forced: true }, {
      sendBeacon: function sendBeacon(url /* , data */) {
        // Validate the native receiver before observable argument conversions.
        if (getUserAgent) getUserAgent(this);
        validateArgumentsLength(arguments.length, 1);
        url = toUSVString(url);
        var data = arguments.length > 1 ? arguments[1] : null;
        if (classof(data) === URL_SEARCH_PARAMS) data = new Blob([serializeBody(data)], { type: FORM_CONTENT_TYPE });
        return call(nativeSendBeacon, this, url, data);
      }
    });
  }
};

// Adapt native BodyInit consumers to polyfilled URLSearchParams. The pure build uses an empty override.
// `NATIVE_INSTANCES` - every instance of the polyfill is a native object.
module.exports = function (NATIVE_INSTANCES) {
  patchFetch(NATIVE_INSTANCES);
  patchXMLHttpRequest();
  patchSendBeacon();
};


/***/ }),
/* 133 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var NATIVE_BIND = __webpack_require__(8);

var FunctionPrototype = Function.prototype;
var apply = FunctionPrototype.apply;
var call = FunctionPrototype.call;

// eslint-disable-next-line es/no-function-prototype-bind, es/no-reflect -- safe
module.exports = typeof Reflect == 'object' && Reflect.apply || (NATIVE_BIND ? call.bind(apply) : function () {
  return call.apply(apply, arguments);
});


/***/ }),
/* 134 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var isCallable = __webpack_require__(14);
var isObject = __webpack_require__(13);
var setPrototypeOf = __webpack_require__(84);

// makes subclassing work correct for wrapped built-ins
module.exports = function ($this, dummy, Wrapper) {
  var NewTarget, NewTargetPrototype;
  if (
    // it can work only with native `setPrototypeOf`
    setPrototypeOf &&
    // we haven't completely correct pre-ES6 way for getting `new.target`, so use this
    isCallable(NewTarget = dummy.constructor) &&
    NewTarget !== Wrapper &&
    isObject(NewTargetPrototype = NewTarget.prototype) &&
    NewTargetPrototype !== Wrapper.prototype
  ) setPrototypeOf($this, NewTargetPrototype);
  return $this;
};


/***/ }),
/* 135 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var TO_STRING_TAG_SUPPORT = __webpack_require__(136);
var isCallable = __webpack_require__(14);
var classofRaw = __webpack_require__(19);
var wellKnownSymbol = __webpack_require__(38);

var TO_STRING_TAG = wellKnownSymbol('toStringTag');
var $Object = Object;

// ES3 wrong here
var CORRECT_ARGUMENTS = classofRaw(function () { return arguments; }()) === 'Arguments';

// fallback for IE11 Script Access Denied error
var tryGet = function (it, key) {
  try {
    return it[key];
  } catch (error) { /* empty */ }
};

// getting tag from ES6+ `Object.prototype.toString`
module.exports = TO_STRING_TAG_SUPPORT ? classofRaw : function (it) {
  var O, tag, result;
  return it === undefined ? 'Undefined' : it === null ? 'Null'
    // @@toStringTag case
    : typeof (tag = tryGet(O = $Object(it), TO_STRING_TAG)) == 'string' ? tag
    // builtinTag case
    : CORRECT_ARGUMENTS ? classofRaw(O)
    // ES3 arguments fallback
    : (result = classofRaw(O)) === 'Object' && isCallable(O.callee) ? 'Arguments' : result;
};


/***/ }),
/* 136 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var wellKnownSymbol = __webpack_require__(38);

var TO_STRING_TAG = wellKnownSymbol('toStringTag');
var test = {};
// eslint-disable-next-line unicorn/no-immediate-mutation -- ES3 syntax limitation
test[TO_STRING_TAG] = 'z';

module.exports = String(test) === '[object z]';


/***/ }),
/* 137 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var defineBuiltIn = __webpack_require__(47);

module.exports = function (target, src, options) {
  for (var key in src) defineBuiltIn(target, key, src[key], options);
  return target;
};


/***/ }),
/* 138 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var call = __webpack_require__(7);
var isCallable = __webpack_require__(14);
var anObject = __webpack_require__(46);
var tryToString = __webpack_require__(36);
var getIteratorMethod = __webpack_require__(139);

var $TypeError = TypeError;

module.exports = function (argument, usingIterator) {
  var iteratorMethod = arguments.length < 2 ? getIteratorMethod(argument) : usingIterator;
  if (isCallable(iteratorMethod)) return anObject(call(iteratorMethod, argument));
  throw new $TypeError(tryToString(argument) + ' is not iterable');
};


/***/ }),
/* 139 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var classof = __webpack_require__(19);
var isNullOrUndefined = __webpack_require__(16);
var getMethod = __webpack_require__(34);
var wellKnownSymbol = __webpack_require__(38);
var USE_SYMBOL_AS_UID = __webpack_require__(33);

var ITERATOR = wellKnownSymbol('iterator');
var ArrayPrototype = Array.prototype;

module.exports = function (it) {
  if (!isNullOrUndefined(it)) {
    var method = getMethod(it, ITERATOR);
    if (method !== undefined) return method;
    // the string key replaces the symbol only in engines without native symbols
    if (!USE_SYMBOL_AS_UID) method = getMethod(it, '@@iterator');
    return method !== undefined ? method : (classof(it) === 'Arguments' ? ArrayPrototype[ITERATOR] : undefined);
  }
};


/***/ }),
/* 140 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $ = __webpack_require__(2);
var getBuiltIn = __webpack_require__(23);
var fails = __webpack_require__(6);
var validateArgumentsLength = __webpack_require__(71);
var toString = __webpack_require__(70);
var USE_NATIVE_URL = __webpack_require__(97);

var URL = getBuiltIn('URL');

// https://github.com/nodejs/node/issues/47505
// https://github.com/denoland/deno/issues/18893
var THROWS_WITHOUT_ARGUMENTS = USE_NATIVE_URL && fails(function () {
  URL.canParse();
});

// Bun ~ 1.0.30 bug
// https://github.com/oven-sh/bun/issues/9250
var WRONG_ARITY = fails(function () {
  return URL.canParse.length !== 1;
});

// Deno 1.33 - 1.37.1 defines it as non-enumerable
// eslint-disable-next-line no-prototype-builtins -- safe
var NON_ENUMERABLE = USE_NATIVE_URL && !URL.propertyIsEnumerable('canParse');

// `URL.canParse` method
// https://url.spec.whatwg.org/#dom-url-canparse
$({ target: 'URL', stat: true, enumerable: true, forced: !THROWS_WITHOUT_ARGUMENTS || WRONG_ARITY || NON_ENUMERABLE }, {
  canParse: function canParse(url) {
    var length = validateArgumentsLength(arguments.length, 1);
    var urlString = toString(url);
    var base = length < 2 || arguments[1] === undefined ? undefined : toString(arguments[1]);
    try {
      return !!new URL(urlString, base);
    } catch (error) {
      return false;
    }
  }
});


/***/ }),
/* 141 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var $ = __webpack_require__(2);
var getBuiltIn = __webpack_require__(23);
var fails = __webpack_require__(6);
var validateArgumentsLength = __webpack_require__(71);
var toString = __webpack_require__(70);
var USE_NATIVE_URL = __webpack_require__(97);

var URL = getBuiltIn('URL');
var nativeParse = getBuiltIn('URL', 'parse');

// Deno 2.9.8 still uses `new this(...)` and throws when `parse` is detached.
// https://github.com/denoland/deno/issues/37104
// NodeJS 22.1 - 22.4 defines it as non-enumerable
// eslint-disable-next-line no-prototype-builtins -- safe
var FORCED = !USE_NATIVE_URL || !URL.propertyIsEnumerable('parse') || fails(function () {
  return nativeParse('https://example.com/').href !== 'https://example.com/';
});

// `URL.parse` method
// https://url.spec.whatwg.org/#dom-url-parse
$({ target: 'URL', stat: true, enumerable: true, forced: FORCED }, {
  parse: function parse(url) {
    var length = validateArgumentsLength(arguments.length, 1);
    var urlString = toString(url);
    var base = length < 2 || arguments[1] === undefined ? undefined : toString(arguments[1]);
    try {
      return new URL(urlString, base);
    } catch (error) {
      return null;
    }
  }
});


/***/ }),
/* 142 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// TODO: Remove this module from `core-js@4`: every engine that passes the `URL` constructor detection
// has the native method, and the polyfill of the constructor defines its own
var $ = __webpack_require__(2);
var call = __webpack_require__(7);
var getBuiltInPrototypeMethod = __webpack_require__(116);

var toString = getBuiltInPrototypeMethod('URL', 'toString');

// `URL.prototype.toJSON` method
// https://url.spec.whatwg.org/#dom-url-tojson
$({ target: 'URL', proto: true, enumerable: true }, {
  toJSON: function toJSON() {
    return call(toString, this);
  }
});


/***/ }),
/* 143 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

// TODO: Remove this module from `core-js@4` since it's replaced to module below
__webpack_require__(123);


/***/ }),
/* 144 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var defineBuiltIn = __webpack_require__(47);
var uncurryThis = __webpack_require__(18);
var create = __webpack_require__(78);
var hasOwn = __webpack_require__(24);
var toUSVString = __webpack_require__(120);
var validateArgumentsLength = __webpack_require__(71);
var ENVIRONMENT = __webpack_require__(32);

// eslint-disable-next-line no-restricted-globals -- the entry point loads the constructor first
var $URLSearchParams = URLSearchParams;
var URLSearchParamsPrototype = $URLSearchParams.prototype;
var append = uncurryThis(URLSearchParamsPrototype.append);
var $delete = uncurryThis(URLSearchParamsPrototype['delete']);
var forEach = uncurryThis(URLSearchParamsPrototype.forEach);
var has = uncurryThis(URLSearchParamsPrototype.has);
var set = uncurryThis(URLSearchParamsPrototype.set);
var push = uncurryThis([].push);
var params = new $URLSearchParams('a=1&a=2&b=3');

params['delete']('a', 1);
// `undefined` case is a Chromium 117 bug
// https://issues.chromium.org/issues/40278437
params['delete']('b', undefined);

if (params + '' !== 'a=2') {
  defineBuiltIn(URLSearchParamsPrototype, 'delete', function (name /* , value */) {
    var length = arguments.length;
    var value = length < 2 ? undefined : arguments[1];
    // Check the receiver before converting user arguments.
    if (typeof name != 'string' || (value !== undefined && typeof value != 'string')) has(this, '');
    validateArgumentsLength(length, 1);
    var key = toUSVString(name);
    if (value === undefined) {
      // Bun 1.0.4-1.0.30 skips the URL update steps unless a pair is removed.
      if (ENVIRONMENT === 'BUN' && !has(this, key)) append(this, key, '');
      return $delete(this, key);
    }
    value = toUSVString(value);
    var entries = [];
    var firstIndexes = create(null);
    var start;
    var matched = false;
    forEach(this, function (v, k) {
      if (k === key) {
        if (start === undefined) start = entries.length;
        if (v === value) {
          matched = true;
          return;
        }
      }
      if (!hasOwn(firstIndexes, k)) firstIndexes[k] = entries.length;
      push(entries, { key: k, value: v });
    });
    if (!matched) {
      // Even without a match, deleting must run the URL update steps.
      while (hasOwn(firstIndexes, key)) key += '\0';
      if (ENVIRONMENT === 'BUN') append(this, key, '');
      return $delete(this, key);
    }
    if (!hasOwn(firstIndexes, key)) return $delete(this, key);
    // Keep the prefix, extending the tail back over keys shared with it.
    var entriesLength = entries.length;
    var index = entriesLength;
    var entry;
    while (index > start) {
      entry = entries[--index];
      if (firstIndexes[entry.key] < start) start = firstIndexes[entry.key];
    }
    // Keep the first surviving entry in place so a bound URL never loses its query.
    entry = entries[start];
    set(this, entry.key, entry.value);
    index = start + 1;
    while (index < entriesLength) {
      entry = entries[index];
      if (firstIndexes[entry.key] === index++) $delete(this, entry.key);
    }
    index = start + 1;
    while (index < entriesLength) {
      entry = entries[index++];
      append(this, entry.key, entry.value);
    }
  }, { enumerable: true, unsafe: true });
}


/***/ }),
/* 145 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var defineBuiltIn = __webpack_require__(47);
var uncurryThis = __webpack_require__(18);
var toUSVString = __webpack_require__(120);
var validateArgumentsLength = __webpack_require__(71);

// eslint-disable-next-line no-restricted-globals -- the entry point loads the constructor first
var $URLSearchParams = URLSearchParams;
var URLSearchParamsPrototype = $URLSearchParams.prototype;
var getAll = uncurryThis(URLSearchParamsPrototype.getAll);
var $has = uncurryThis(URLSearchParamsPrototype.has);
var params = new $URLSearchParams('a=1');

// `undefined` case is a Chromium 117 bug
// https://issues.chromium.org/issues/40278437
if (params.has('a', 2) || !params.has('a', undefined)) {
  defineBuiltIn(URLSearchParamsPrototype, 'has', function has(name /* , value */) {
    var length = arguments.length;
    var value = length < 2 ? undefined : arguments[1];
    // Check the receiver before converting user arguments.
    if (typeof name != 'string' || (value !== undefined && typeof value != 'string')) $has(this, '');
    validateArgumentsLength(length, 1);
    var key = toUSVString(name);
    if (value === undefined) return $has(this, key);
    value = toUSVString(value);
    var values = getAll(this, key);
    var index = 0;
    while (index < values.length) {
      if (values[index++] === value) return true;
    } return false;
  }, { enumerable: true, unsafe: true });
}


/***/ }),
/* 146 */
/***/ (function(module, exports, __webpack_require__) {

"use strict";

var DESCRIPTORS = __webpack_require__(5);
var uncurryThis = __webpack_require__(18);
var defineBuiltInAccessor = __webpack_require__(88);

// eslint-disable-next-line no-restricted-globals -- the entry point loads the constructor first
var URLSearchParamsPrototype = URLSearchParams.prototype;
var forEach = uncurryThis(URLSearchParamsPrototype.forEach);

// `URLSearchParams.prototype.size` getter
// https://github.com/whatwg/url/pull/734
if (DESCRIPTORS && !('size' in URLSearchParamsPrototype)) {
  defineBuiltInAccessor(URLSearchParamsPrototype, 'size', {
    get: function size() {
      var count = 0;
      forEach(this, function () { count++; });
      return count;
    },
    configurable: true,
    enumerable: true
  });
}


/***/ })
/******/ ]); }();

Function.prototype.toString = toString;
delete globalThis['__core-js_shared__'];
}
// The sandbox takes only text as the result
'';
