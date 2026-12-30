/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

// The program a Lambda MicroVM image starts. It answers the lifecycle hooks, and moves files for the task's script, so
// that the task's own image needs neither curl nor certificates. It uses the standard library only, because it is
// compiled while the MicroVM image is built.
package main

import (
	"crypto/tls"
	"crypto/x509"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"log"
	"net"
	"net/http"
	"net/url"
	"os"
	"os/exec"
	"sync"
	"time"
)

const (
	certificates = "/bytechef/ca-certificates.crt"
	hookPath     = "/aws/lambda-microvms/runtime/v1/"
	script       = "/var/lib/bytechef/stage/run.sh"
	stage        = "/var/lib/bytechef/stage"
)

func main() {
	var err error

	switch {
	case len(os.Args) == 2 && os.Args[1] == "serve":
		err = serve()
	case len(os.Args) == 4 && os.Args[1] == "get":
		err = download(os.Args[2], os.Args[3])
	case len(os.Args) == 4 && os.Args[1] == "put":
		err = upload(os.Args[2], os.Args[3])
	default:
		err = errors.New("usage: agent serve | get <file> <url> | put <file> <url>")
	}

	if err != nil {
		fmt.Fprintln(os.Stderr, err)
		os.Exit(1)
	}
}

func serve() error {
	var once sync.Once

	http.HandleFunc(hookPath+"ready", func(writer http.ResponseWriter, request *http.Request) {
		writer.WriteHeader(http.StatusOK)
	})

	http.HandleFunc(hookPath+"run", func(writer http.ResponseWriter, request *http.Request) {
		var body struct {
			RunHookPayload string `json:"runHookPayload"`
		}

		if err := json.NewDecoder(request.Body).Decode(&body); err != nil || body.RunHookPayload == "" {
			http.Error(writer, "the run hook got no script address", http.StatusBadRequest)

			return
		}

		once.Do(func() { go run(body.RunHookPayload) })

		writer.WriteHeader(http.StatusOK)
	})

	return http.ListenAndServe(":9000", nil)
}

func run(address string) {
	if err := os.MkdirAll(stage, 0o700); err != nil {
		log.Println("could not create the staging directory:", err)

		return
	}

	for attempt := 0; attempt < 8; attempt++ {
		err := download(script, address)
		if err == nil {
			command := exec.Command("sh", script)

			command.Stdout = os.Stdout
			command.Stderr = os.Stderr

			if err := command.Run(); err != nil {
				log.Println("the script failed:", err)
			}

			return
		}

		log.Println("could not download the script:", err)
		time.Sleep(3 * time.Second)
	}
}

func client() *http.Client {
	transport := &http.Transport{
		DialContext:         (&net.Dialer{Timeout: 20 * time.Second}).DialContext,
		Proxy:               http.ProxyFromEnvironment,
		TLSHandshakeTimeout: 20 * time.Second,
	}

	if pem, err := os.ReadFile(certificates); err == nil {
		pool := x509.NewCertPool()

		if pool.AppendCertsFromPEM(pem) {
			transport.TLSClientConfig = &tls.Config{MinVersion: tls.VersionTLS12, RootCAs: pool}
		}
	}

	return &http.Client{Transport: transport}
}

func download(path string, address string) error {
	response, err := client().Get(address)
	if err != nil {
		return withoutAddress(err)
	}

	defer response.Body.Close()

	if err := check(response); err != nil {
		return err
	}

	file, err := os.OpenFile(path, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0o600)
	if err != nil {
		return err
	}

	if _, err := io.Copy(file, response.Body); err != nil {
		file.Close()

		return err
	}

	return file.Close()
}

func upload(path string, address string) error {
	file, err := os.Open(path)
	if err != nil {
		return err
	}

	defer file.Close()

	info, err := file.Stat()
	if err != nil {
		return err
	}

	var body io.Reader = file

	if info.Size() == 0 {
		body = http.NoBody
	}

	request, err := http.NewRequest(http.MethodPut, address, body)
	if err != nil {
		return withoutAddress(err)
	}

	request.ContentLength = info.Size()

	response, err := client().Do(request)
	if err != nil {
		return withoutAddress(err)
	}

	defer response.Body.Close()

	return check(response)
}

func check(response *http.Response) error {
	if response.StatusCode/100 != 2 {
		return fmt.Errorf("the staging bucket answered %s", response.Status)
	}

	return nil
}

// A signed address grants access to the object, so an error message must not repeat it.
func withoutAddress(err error) error {
	var urlError *url.Error

	if errors.As(err, &urlError) {
		return urlError.Err
	}

	return err
}
