(ns kmet.host.test-self-contained
  "Guard: kmet.host.* may require only sibling kmet.host.* namespaces,
   statically or through a literal `(requiring-resolve 'kmet.…)`. The queue
   primitives also have to work inside a bare SCI context, because extensions
   reach them through one."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is]]
            [babashka.fs :as fs]
            [sci.core :as sci]))

(defn- source-files [root]
  (letfn [(walk [dir]
            (mapcat (fn [f] (if (fs/directory? f) (walk f) [f]))
                    (fs/list-dir dir)))]
    (->> (walk root)
         (filter #(re-find #"\.clj[ca]?$" (str %)))
         (map str)
         sort)))

(defn- read-forms [path]
  (with-open [r (java.io.PushbackReader. (io/reader path))]
    (let [eof (Object.)]
      (binding [*read-eval* false]
        (loop [acc []]
          (let [form (read {:eof eof :auto-resolve (fn [alias] (symbol "kmet.scan" (name alias)))} r)]
            (if (identical? form eof)
              acc
              (recur (conj acc form)))))))))

(defn- ns-requires [ns-form]
  (when (and (seq? ns-form) (= 'ns (first ns-form)))
    (let [clause (some #(when (and (seq? %) (= :require (first %))) (rest %))
                       ns-form)]
      (if clause
        (letfn [(libs [form prefix]
                  (cond
                    (vector? form) (when (symbol? (first form))
                                     [(symbol (str prefix (when prefix ".") (first form)))])
                    (list? form) (mapcat #(libs % (first form)) (rest form))
                    (symbol? form) [(symbol (str prefix (when prefix ".") form))]
                    :else []))]
          (->> (mapcat #(libs % nil) clause)
               (filter #(str/starts-with? (str %) "kmet."))
               (remove #(str/starts-with? (str %) "kmet.host."))
               distinct
               set))
        #{}))))

(defn- upward-requires [path]
  (when-let [ns-form (first (read-forms path))]
    (ns-requires ns-form)))

(defn- quoted-symbol [form]
  (let [form (if (and (seq? form) (= 'quote (first form))) (second form) form)]
    (when (symbol? form) form)))

(defn- requiring-resolve-targets [path]
  (->> (read-forms path)
       (tree-seq coll? seq)
       (keep (fn [form]
               (when (and (seq? form) (= 'requiring-resolve (first form)))
                 (let [v (quoted-symbol (second form))]
                   (when (and v (str/starts-with? (str v) "kmet.host."))
                     v)))))
       distinct))

(deftest host-is-self-contained
  (doseq [f (source-files "src/kmet/host")
          :let [deps (upward-requires f)]]
    (is (empty? deps)
        (str f " must not require kmet.* namespaces outside kmet.host.*, found: "
             (vec deps)))))

(deftest host-does-not-resolve-upward-at-runtime
  (doseq [f (source-files "src/kmet/host")
          :let [targets (requiring-resolve-targets f)]]
    (is (empty? targets)
        (str f " resolves an upper-layer namespace at runtime: " (vec targets)
             " — return the value or do without the diagnostic, never require"
             " upward"))))

(deftest the-queue-runs-inside-a-sandbox
  (let [ctx (sci/init {:namespaces
                       {'kmet.host.concurrent
                        (into {}
                              (for [[sym v] (ns-publics 'kmet.host.concurrent)]
                                [sym @v]))}})]
    (is (= :handed-over
           (sci/eval-string* ctx
                             "(let [q (kmet.host.concurrent/queue)]
                                (kmet.host.concurrent/put! q :handed-over)
                                (kmet.host.concurrent/take! q))"))
        "put!/take! work with no host classes available")
    (is (= :kmet.host.concurrent/closed
           (sci/eval-string* ctx
                             "(let [q (kmet.host.concurrent/queue)]
                                (kmet.host.concurrent/close! q)
                                (kmet.host.concurrent/take! q))"))
        "and so does close!, marker and all")))
