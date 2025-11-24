package knapsack

import (
	"sync"
)

type Actor interface {
	Receive(message interface{})
}

type ActorRef struct {
	mailbox chan interface{}
	actor   Actor
}

func (ref *ActorRef) Tell(message interface{}) {
	ref.mailbox <- message
}

type ActorSystem struct {
	wg sync.WaitGroup
}

func NewActorSystem() *ActorSystem {
	return &ActorSystem{}
}

func (system *ActorSystem) ActorOf(actor Actor) *ActorRef {
	ref := &ActorRef{
		mailbox: make(chan interface{}, 100),
		actor:   actor,
	}

	system.wg.Add(1)
	go func() {
		defer system.wg.Done()
		for msg := range ref.mailbox {
			actor.Receive(msg)
		}
	}()

	return ref
}